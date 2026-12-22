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

        let existing = storage::managed(config)?;
        storage::with_unlocked(data_root, || {
            for (name, data) in &payloads {
                storage::replace(&config.join(name), data, 0o771)?;
            }
            for old in existing {
                let name = old
                    .file_name()
                    .and_then(|n| n.to_str())
                    .ok_or("文件名无效")?;
                if name != "files.ini" && !names.iter().any(|n| n == name) {
                    fs::remove_file(&old).map_err(|e| format!("清理 {name} 失败: {e}"))?;
                }
            }
            storage::replace(
                &config.join("files.ini"),
                format!("{mode}\n").as_bytes(),
                0o771,
            )?;
            let paths = storage::managed(config)?;
            storage::command("chown", &["root:system"], &paths)?;
            storage::command("restorecon", &["-F"], &paths)?;
            Ok(())
        })?;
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
