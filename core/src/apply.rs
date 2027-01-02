use crate::rules::MODES;
use crate::storage;
use std::fs;
use std::path::Path;
use std::process::Command;

pub fn thermal_dir() -> String {
    std::env::var("ECLIPSE_THERMAL").unwrap_or_else(|_| "/data/vendor/thermal".to_string())
}

pub fn config_dir() -> String {
    format!("{}/config", thermal_dir())
}

fn daemon_pid() -> Option<u32> {
    let out = Command::new("pidof").arg("mi_thermald").output().ok()?;
    String::from_utf8_lossy(&out.stdout)
        .split_whitespace()
        .next()?
        .parse()
        .ok()
}

pub(crate) fn restart_thermald() -> bool {
    use std::time::{Duration, Instant};
    let old = daemon_pid();
    let ctl = |op: &str| {
        Command::new("setprop")
            .args([op, "mi_thermald"])
            .status()
            .is_ok_and(|r| r.success())
    };
    if !ctl("ctl.restart") {
        return false;
    }
    let until = Instant::now() + Duration::from_secs(5);
    let mut delay = 15;
    while Instant::now() < until {
        std::thread::sleep(Duration::from_millis(delay));
        if let Some(id) = daemon_pid() {
            if Some(id) != old {
                return true;
            }
        }
        delay = (delay * 2).min(250);
    }
    if daemon_pid().is_none() && ctl("ctl.start") {
        for _ in 0..10 {
            std::thread::sleep(Duration::from_millis(50));
            if let Some(id) = daemon_pid() {
                return Some(id) != old;
            }
        }
    }
    false
}

fn entries(dir: &Path) -> std::io::Result<impl Iterator<Item = std::io::Result<fs::DirEntry>>> {
    Ok(fs::read_dir(dir)?.filter(|item| {
        !item.as_ref().is_ok_and(|e| {
            e.file_name().to_str().is_some_and(crate::text::is_map_conf)
                && e.file_type().is_ok_and(|t| t.is_file())
        })
    }))
}

pub(crate) fn empty(dir: &Path) -> Result<bool, String> {
    entries(dir).and_then(|mut it| it.next().transpose())
        .map(|entry| entry.is_none())
        .map_err(|e| format!("{}: {e}", dir.display()))
}

fn same_file_contents(a: &Path, b: &Path) -> std::io::Result<bool> {
    use std::io::Read;
    let mut left = fs::File::open(a)?;
    let mut right = fs::File::open(b)?;
    if left.metadata()?.len() != right.metadata()?.len() {
        return Ok(false);
    }
    let (mut x, mut y) = ([0u8; 8192], [0u8; 8192]);
    loop {
        let n = left.read(&mut x)?;
        if n == 0 {
            return Ok(right.read(&mut y)? == 0);
        }
        right.read_exact(&mut y[..n])?;
        if x[..n] != y[..n] {
            return Ok(false);
        }
    }
}

fn stock_files(dir: &Path, factory: &Path) -> bool {
    let Ok(entries) = entries(dir) else {
        return false;
    };
    let mut normal = false;
    for entry in entries {
        let Ok(entry) = entry else {
            return false;
        };
        if !entry.file_type().is_ok_and(|t| t.is_file()) {
            return false;
        }
        let name = entry.file_name();
        if name == "thermal.current.ini" {
            continue;
        }
        if !name.to_str().is_some_and(crate::text::is_thermal_conf)
            || !same_file_contents(&entry.path(), &factory.join(&name)).unwrap_or(false)
        {
            return false;
        }
        normal |= name == "thermal-normal.conf";
    }
    normal
}

fn matches_factory(dir: &Path) -> bool {
    ["/odm/etc", "/vendor/etc"]
        .iter()
        .any(|base| stock_files(dir, Path::new(base)))
}

fn restore_official(root: &Path, dir: &Path) -> Result<(), String> {
    storage::protect(false)?;
    crate::brightness::restore()?;
    storage::replace(&root.join("thermal_lock"), b"0\n", 0o600)?;
    for entry in entries(dir).map_err(|e| e.to_string())? {
        let entry = entry.map_err(|e| e.to_string())?;
        let path = entry.path();
        let kind = entry.file_type().map_err(|e| e.to_string())?;
        let result = if kind.is_dir() {
            fs::remove_dir_all(&path)
        } else {
            fs::remove_file(&path)
        };
        result.map_err(|e| format!("无法清理 {}：{e}", path.display()))?;
    }
    if !empty(dir)? {
        return Err("温控目录仍有文件，请刷新检查".into());
    }
    Ok(())
}

fn install_mode(
    config: &Path,
    payloads: &[(String, Vec<u8>)],
    mode: &str,
    switching: bool,
) -> Result<(), String> {
    use std::os::unix::fs::DirBuilderExt;
    let parent = config.parent().ok_or("温控目录无效")?;
    let existing = if switching {
        entries(config)
            .map_err(|e| e.to_string())?
            .map(|entry| {
                let entry = entry.map_err(|e| e.to_string())?;
                let kind = entry.file_type().map_err(|e| e.to_string())?;
                let name = entry.file_name();
                if !kind.is_file()
                    || entry.path().is_symlink()
                    || (name != "files.ini" && name != "thermal.current.ini" && !name.to_str().is_some_and(crate::text::is_thermal_conf))
                {
                    return Err(format!("配置目录含有未管理项目，已中止切换：{}", entry.path().display()));
                }
                Ok(entry.path())
            })
            .collect::<Result<Vec<_>, String>>()?
    } else {
        storage::managed(config)?
    };
    let backup = parent.join(format!(".eclipse-rollback-{}", std::process::id()));
    fs::DirBuilder::new()
        .mode(0o700)
        .create(&backup)
        .map_err(|e| format!("无法建立回滚目录，未写入配置：{e}"))?;
    let mut saved = Vec::new();
    let mut written = Vec::new();
    let result = (|| -> Result<(), String> {
        for path in &existing {
            let dest = backup.join(path.file_name().ok_or("文件名无效")?);
            fs::rename(path, &dest).map_err(|e| format!("无法清空 {}：{e}", path.display()))?;
            saved.push((path, dest));
        }
        if switching && !empty(config)? {
            return Err("配置目录被其他进程写入，已中止切换".into());
        }
        for (name, data) in payloads {
            let path = config.join(name);
            storage::replace(&path, data, 0o771)?;
            written.push(path);
        }
        let marker = config.join("files.ini");
        storage::replace(&marker, format!("{mode}\n").as_bytes(), 0o771)?;
        written.push(marker);
        storage::command("chown", &["root:system"], &written)?;
        storage::command("restorecon", &["-F"], &written)?;
        if mode == "factory" {
            for (name, data) in payloads {
                if fs::read(config.join(name)).map_err(|e| e.to_string())? != *data {
                    return Err(format!("原厂文件校验失败：{name}"));
                }
            }
        }
        Ok(())
    })();
    if let Err(reason) = result {
        let mut errors = Vec::new();
        for path in written {
            if let Err(e) = fs::remove_file(&path) {
                if e.kind() != std::io::ErrorKind::NotFound {
                    errors.push(format!("{}：{e}", path.display()));
                }
            }
        }
        for (path, copy) in saved {
            if let Err(e) = fs::rename(&copy, path) {
                errors.push(format!("{}：{e}", copy.display()));
            }
        }
        if let Err(e) = fs::remove_dir(&backup) {
            errors.push(format!("{}：{e}", backup.display()));
        }
        return if errors.is_empty() {
            Err(format!("模式写入失败，已回滚至原配置：{reason}"))
        } else {
            Err(format!(
                "模式写入失败：{reason}；回滚失败：{}",
                errors.join("；")
            ))
        };
    }
    fs::remove_dir_all(&backup).map_err(|e| format!("配置已写入，临时目录清理失败：{e}"))
}

pub fn apply(data_root: &Path, device: &str, mode: &str) -> Result<(), String> {
    apply_inner(data_root, device, mode, true)
}

pub fn repair(data_root: &Path, device: &str, mode: &str) -> Result<(), String> {
    apply_inner(data_root, device, mode, false)
}

pub(crate) fn factory_dir() -> Result<std::path::PathBuf, String> {
    let roots = if std::env::var_os("ECLIPSE_THERMAL").is_some() {
        vec![Path::new(&thermal_dir()).join("factory")]
    } else {
        vec!["/odm/etc".into(), "/vendor/etc".into()]
    };
    roots
        .into_iter()
        .find(|p| p.join("thermal-normal.conf").is_file())
        .ok_or_else(|| "找不到原厂温控文件".into())
}

fn apply_inner(data_root: &Path, device: &str, mode: &str, switching: bool) -> Result<(), String> {
    if mode != "official" && (device.is_empty() || device.starts_with('.') || device.contains('/'))
    {
        return Err("无效设备代号".into());
    }
    if !matches!(mode, "official" | "factory") && !MODES.contains(&mode) {
        return Err("模式无效".into());
    }
    let cfg = config_dir();
    let config = Path::new(&cfg);

    if config.is_symlink() || !config.is_dir() || Path::new(&thermal_dir()).is_symlink() {
        return Err("温控目录无效".into());
    }
    if mode == "official" {
        restore_official(data_root, config)?;
    } else {
        let src = if mode == "factory" {
            factory_dir()?
        } else {
            data_root.join(device).join(mode)
        };
        let names = {
            if !src.is_dir() {
                return Err(format!("缺少本地模式目录 {}", src.display()));
            }
            if !src.join("thermal-normal.conf").is_file() {
                return Err(format!(
                    "模板不完整: {}/thermal-normal.conf 不存在",
                    src.display()
                ));
            }
            let names: Vec<String> = storage::managed(&src)?
                .into_iter()
                .filter_map(|p| {
                    p.file_name()?
                        .to_str()
                        .filter(|n| crate::text::is_thermal_conf(n))
                        .map(str::to_owned)
                })
                .collect();
            if names.is_empty() {
                return Err(format!("模板目录为空: {}", src.display()));
            }
            names
        };

        let mut payloads: Vec<(String, Vec<u8>)> = Vec::with_capacity(names.len());
        for name in &names {
            let data =
                fs::read(src.join(name)).map_err(|e| format!("读取模板 {} 失败: {}", name, e))?;
            if mode == "factory" && name == "thermal-normal.conf" && data.is_empty() {
                return Err("原厂主配置为空，已取消写入".into());
            }
            payloads.push((name.clone(), data));
        }

        storage::with_unlocked(data_root, || {
            install_mode(config, &payloads, mode, switching)
        })?;
    }
    if !restart_thermald() {
        return Err("配置已写入，未确认温控服务完成重启，请刷新检查".into());
    }

    if mode == "official" && !empty(config)? && !matches_factory(config) {
        return Err("服务重启后目录不为空，请刷新检查".into());
    }
    Ok(())
}

pub fn current_mode() -> Option<String> {
    let dir = std::path::PathBuf::from(config_dir());
    if empty(&dir).ok()? {
        return Some("official".to_string());
    }
    match fs::read_to_string(dir.join("files.ini")) {
        Ok(s) => Some(s.trim().to_string()),
        Err(e) if e.kind() == std::io::ErrorKind::NotFound && matches_factory(&dir) => {
            Some("official".to_string())
        }
        Err(_) => None,
    }
}

#[cfg(test)]
mod restore_tests {
    use super::*;
    #[test]
    fn factory_copy_and_unknown_files() {
        let tmp = std::env::temp_dir().join(format!("eclipse-stock-{}", std::process::id()));
        let dir = tmp.join("config");
        let factory = tmp.join("factory");
        fs::create_dir(&tmp).unwrap();
        fs::create_dir(&dir).unwrap();
        fs::create_dir(&factory).unwrap();
        fs::write(dir.join("thermal-map.conf"), [0xff]).unwrap();
        assert!(empty(&dir).unwrap());
        assert!(storage::managed(&dir).unwrap().is_empty());
        let marker = dir.join("thermal.current.ini");
        fs::write(&marker, b"local_cool\n").unwrap();
        assert!(!stock_files(&dir, &factory));
        for path in [&dir, &factory] {
            fs::write(path.join("thermal-normal.conf"), vec![7; 18000]).unwrap();
        }
        assert!(stock_files(&dir, &factory));
        fs::write(dir.join("thermal-normal.conf"), vec![8; 18000]).unwrap();
        assert!(!stock_files(&dir, &factory));
        fs::remove_dir_all(tmp).unwrap();
    }
}
