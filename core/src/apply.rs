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
    // 非本应用文件移入私有目录，不递归删除未知目录或跟随链接。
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
            fs::rename(&path, backup.join(name))
                .map_err(|e| format!("无法移出 {}，已停止还原：{e}", path.display()))?;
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

    if mode == "official" && !empty(config)? {
        return Err("服务重启后目录不为空，请刷新检查".into());
    }
    Ok(())
}

pub fn current_mode() -> Option<String> {
    let dir = std::path::PathBuf::from(config_dir());
    if empty(&dir).ok()? {
        return Some("official".to_string());
    }
    fs::read_to_string(dir.join("files.ini"))
        .ok()
        .map(|s| s.trim().to_string())
}
