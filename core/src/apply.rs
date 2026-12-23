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

fn empty(dir: &Path) -> Result<bool, String> {
    Ok(fs::read_dir(dir)
        .map_err(|e| e.to_string())?
        .next()
        .is_none())
}

// Android 上不同加密策略的目录即使位于同一分区，rename 也可能返回 EXDEV。
fn backup_extra(src: &Path, dst: &Path) -> Result<(), String> {
    use std::os::unix::fs::OpenOptionsExt;
    let meta = src.symlink_metadata().map_err(|e| e.to_string())?;
    if meta.is_dir() {
        return fs::rename(src, dst)
            .map_err(|e| format!("请先手动移出目录 {}：{e}", src.display()));
    }
    if !meta.is_file() {
        return Err(format!("已保留特殊文件，请手动检查 {}", src.display()));
    }
    let result = (|| -> std::io::Result<()> {
        let mut input = fs::File::open(src)?;
        let mut copy = fs::OpenOptions::new()
            .create_new(true)
            .write(true)
            .mode(0o600)
            .open(dst)?;
        std::io::copy(&mut input, &mut copy)?;
        copy.sync_all()?;
        drop(copy);
        if !same_file_contents(src, dst)? {
            return Err(std::io::Error::other("文件内容发生变化"));
        }
        Ok(())
    })();
    result.map_err(|e| format!("备份校验失败，已保留 {}：{e}", src.display()))?;
    fs::remove_file(src).map_err(|e| format!("备份成功，清理 {} 失败：{e}", src.display()))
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
    let Ok(entries) = dir.read_dir() else {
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
    if dir.is_symlink() || !dir.is_dir() || Path::new(&thermal_dir()).is_symlink() {
        return Err("温控目录无效，已停止还原".into());
    }
    let entries = fs::read_dir(dir)
        .map_err(|e| e.to_string())?
        .collect::<Result<Vec<_>, _>>()
        .map_err(|e| e.to_string())?;
    let mut extras = Vec::new();
    for entry in &entries {
        let name = entry.file_name();
        let name = name.to_string_lossy();
        if name != "files.ini" && !crate::text::is_thermal_conf(&name) {
            extras.push(entry.path());
        }
    }
    storage::protect(false)?;
    storage::replace(&root.join("thermal_lock"), b"0\n", 0o600)?;
    if !extras.is_empty() {
        let backup = root.join(format!(
            "restore-{}-{}",
            std::process::id(),
            std::time::SystemTime::now()
                .duration_since(std::time::UNIX_EPOCH)
                .map_err(|e| e.to_string())?
                .as_nanos()
        ));
        fs::create_dir(&backup).map_err(|e| e.to_string())?;
        for path in extras {
            let name = path.file_name().ok_or("无效文件名")?;
            if let Err(error) = backup_extra(&path, &backup.join(name)) {
                let _ = fs::remove_dir(&backup);
                return Err(error);
            }
        }
    }
    for path in storage::managed(dir)? {
        fs::remove_file(&path).map_err(|e| format!("无法清理 {}：{e}", path.display()))?;
    }
    if !empty(dir)? {
        return Err("温控目录仍有文件，请刷新检查".into());
    }
    Ok(())
}

// replace 只替换目录项，不改原 inode。先在同一文件系统留硬链接，
// 回滚时无需分配文件数据，也不依赖失败的 chown / restorecon。
fn install_mode(config: &Path, payloads: &[(String, Vec<u8>)], mode: &str) -> Result<(), String> {
    use std::os::unix::fs::DirBuilderExt;
    let existing = storage::managed(config)?;
    let backup = config.join(format!(".eclipse-rollback-{}", std::process::id()));
    fs::DirBuilder::new()
        .mode(0o700)
        .create(&backup)
        .map_err(|e| format!("无法创建备份，未写入配置：{e}"))?;
    let mut saved = Vec::new();
    let mut changed = Vec::new();
    let result = (|| -> Result<(), String> {
        for path in &existing {
            let dest = backup.join(path.file_name().ok_or("文件名无效")?);
            fs::hard_link(path, &dest).map_err(|e| format!("备份 {} 失败：{e}", path.display()))?;
            saved.push((path, dest));
        }
        for (name, data) in payloads {
            let path = config.join(name);
            storage::replace(&path, data, 0o771)?;
            changed.push(path);
        }
        let marker = config.join("files.ini");
        for old in &existing {
            if old != &marker && !changed.contains(old) {
                fs::remove_file(old).map_err(|e| format!("清理 {} 失败：{e}", old.display()))?;
                changed.push(old.clone());
            }
        }
        storage::replace(&marker, format!("{mode}\n").as_bytes(), 0o771)?;
        changed.push(marker);
        let paths = storage::managed(config)?;
        storage::command("chown", &["root:system"], &paths)?;
        storage::command("restorecon", &["-F"], &paths)
    })();

    let mut errors = Vec::new();
    if result.is_err() {
        for path in &changed {
            if !existing.contains(path) {
                if let Err(e) = fs::remove_file(path) {
                    if e.kind() != std::io::ErrorKind::NotFound {
                        errors.push(format!("移除 {}：{e}", path.display()));
                    }
                }
            }
        }
    }
    // 即使某项恢复失败也继续恢复其余项；失败的备份留给人工恢复。
    for (path, copy) in saved {
        let action = if result.is_err() && changed.contains(path) {
            fs::rename(&copy, path)
        } else {
            fs::remove_file(&copy)
        };
        if let Err(e) = action {
            errors.push(format!("{}：{e}", copy.display()));
        }
    }
    if let Err(e) = fs::remove_dir(&backup) {
        errors.push(format!("{}：{e}", backup.display()));
    }
    match result {
        Ok(()) if errors.is_empty() => Ok(()),
        Ok(()) => Err(format!("配置已写入，备份清理失败：{}", errors.join("；"))),
        Err(e) if errors.is_empty() && changed.is_empty() => Err(format!("未改动原配置：{e}")),
        Err(e) if errors.is_empty() => Err(format!("模式写入失败，已回滚至原配置：{e}")),
        Err(e) => Err(format!(
            "模式写入失败：{e}；回滚或清理失败：{}",
            errors.join("；")
        )),
    }
}

pub fn apply(data_root: &Path, device: &str, mode: &str) -> Result<(), String> {
    if mode != "official" && (device.is_empty() || device.starts_with('.') || device.contains('/'))
    {
        return Err("无效设备代号".into());
    }
    if mode != "official" && !MODES.contains(&mode) {
        return Err("模式无效".into());
    }
    let cfg = config_dir();
    let config = Path::new(&cfg);

    if mode == "official" {
        restore_official(data_root, config)?;
    } else {
        let src = data_root.join(device).join(mode);
        let names = {
            if !src.is_dir() {
                return Err(format!("缺少本地模式目录 {}", src.display()));
            }
            if !src.join("thermal-normal.conf").exists() {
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

        // 模板全部读入内存后再动现有配置: 读失败时保持原状
        let mut payloads: Vec<(String, Vec<u8>)> = Vec::with_capacity(names.len());
        for name in &names {
            let data =
                fs::read(src.join(name)).map_err(|e| format!("读取模板 {} 失败: {}", name, e))?;
            payloads.push((name.clone(), data));
        }

        storage::with_unlocked(data_root, || install_mode(config, &payloads, mode))?;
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
        let marker = dir.join("thermal.current.ini");
        fs::write(&marker, b"local_cool\n").unwrap();
        assert!(!stock_files(&dir, &factory));
        for path in [&dir, &factory] {
            fs::write(path.join("thermal-normal.conf"), vec![7; 18000]).unwrap();
        }
        assert!(stock_files(&dir, &factory));
        fs::write(dir.join("thermal-normal.conf"), vec![8; 18000]).unwrap();
        assert!(!stock_files(&dir, &factory));
        assert!(backup_extra(&marker, &tmp.join("absent/copy")).is_err());
        assert!(marker.exists());
        backup_extra(&marker, &tmp.join("copy")).unwrap();
        assert!(!marker.exists());
        assert_eq!(fs::read(tmp.join("copy")).unwrap(), b"local_cool\n");
        fs::remove_dir_all(tmp).unwrap();
    }
}
