use std::{
    fs::{self, OpenOptions},
    io::Write,
    os::unix::fs::OpenOptionsExt,
    path::{Path, PathBuf},
    process::Command,
};

pub fn valid(name: &str) -> bool {
    name.len() > 5
        && name.ends_with(".conf")
        && name
            .bytes()
            .all(|b| b.is_ascii_alphanumeric() || b"._-".contains(&b))
}

pub fn command(cmd: &str, args: &[&str], paths: &[PathBuf]) -> Result<(), String> {
    if paths.is_empty() {
        return Ok(());
    }
    let result = Command::new(cmd)
        .args(args)
        .args(paths)
        .output()
        .map_err(|e| format!("{cmd}: {e}"))?;
    if result.status.success() {
        Ok(())
    } else {
        Err(format!(
            "{cmd} 失败：{}",
            String::from_utf8_lossy(&result.stderr).trim()
        ))
    }
}

pub fn replace(path: &Path, data: &[u8], mode: u32) -> Result<(), String> {
    replace_prepared(path, data, mode, |_, _| Ok(()))
}

pub fn replace_prepared(
    path: &Path,
    data: &[u8],
    mode: u32,
    prepare: impl FnOnce(&Path, &fs::File) -> std::io::Result<()>,
) -> Result<(), String> {
    use std::os::unix::fs::PermissionsExt;
    if path.is_symlink() {
        return Err(format!("拒绝覆盖链接 {}", path.display()));
    }
    use std::sync::atomic::{AtomicU64, Ordering};
    static NEXT: AtomicU64 = AtomicU64::new(0);
    let tmp = path.with_file_name(format!(
        ".eclipse-{}-{}.tmp",
        std::process::id(),
        NEXT.fetch_add(1, Ordering::Relaxed)
    ));
    let mut f = OpenOptions::new()
        .write(true)
        .create_new(true)
        .mode(0o600)
        .open(&tmp)
        .map_err(|e| format!("{}: {e}", tmp.display()))?;
    let result = (|| -> std::io::Result<()> {
        f.write_all(data)?;
        f.set_permissions(fs::Permissions::from_mode(mode))?;
        prepare(&tmp, &f)?;
        drop(f);
        fs::rename(&tmp, path)
    })();
    if result.is_err() {
        let _ = fs::remove_file(tmp);
    }
    result.map_err(|e| format!("{}: {e}", path.display()))
}

pub fn managed(dir: &Path) -> Result<Vec<PathBuf>, String> {
    if dir.is_symlink() {
        return Err(format!("配置目录不能为符号链接: {}", dir.display()));
    }
    let mut files = vec![];
    for entry in fs::read_dir(dir).map_err(|e| format!("{}: {e}", dir.display()))? {
        let entry = entry.map_err(|e| e.to_string())?;
        let name = entry.file_name();
        let name = name.to_string_lossy();
        if name == "files.ini" || crate::text::is_thermal_conf(&name) {
            if !entry.file_type().map_err(|e| e.to_string())?.is_file() {
                return Err(format!("不是普通文件：{name}"));
            }
            files.push(entry.path());
        }
    }
    Ok(files)
}

pub fn protect(locked: bool) -> Result<(), String> {
    let dir = PathBuf::from(crate::apply::config_dir());
    protect_files(locked, true, &dir)
}

fn protect_files(locked: bool, display: bool, dir: &Path) -> Result<(), String> {
    let mut paths = managed(dir)?;
    if display {
        if let Some(path) = crate::brightness::managed_path()? { paths.push(path); }
    }
    if !locked {
        paths.push(dir.to_path_buf());
        paths.push(crate::apply::thermal_dir().into());
    }
    command("chattr", &[if locked { "+i" } else { "-i" }], &paths)
}

pub fn preference(root: &Path) -> Result<Option<bool>, String> {
    let path = root.join("thermal_lock");
    match fs::read_to_string(&path) {
        Ok(value) => match value.trim() {
            "1" => Ok(Some(true)),
            "0" => Ok(Some(false)),
            _ => Err(format!("锁定设置无效：{}", path.display())),
        },
        Err(e) if e.kind() == std::io::ErrorKind::NotFound => Ok(None),
        Err(e) => Err(format!("{}: {e}", path.display())),
    }
}

// 首次接管时检查所有受管文件；部分 ROM 的 lsattr 即使读取失败也返回 0。
pub fn effective_lock(saved: Option<bool>) -> Result<bool, String> {
    if let Some(value) = saved {
        return Ok(value);
    }
    let files = managed(Path::new(&crate::apply::config_dir()))?;
    if files.is_empty() {
        return Ok(false);
    }
    let output = Command::new("lsattr")
        .args(&files)
        .output()
        .map_err(|e| format!("lsattr: {e}"))?;
    if !output.status.success() || !output.stderr.is_empty() {
        return Err(format!(
            "lsattr 失败（{}）：{}",
            output.status,
            String::from_utf8_lossy(&output.stderr).trim()
        ));
    }
    let mut pending: std::collections::HashSet<_> = files.into_iter().collect();
    let mut locked = false;
    let invalid = "无法完整读取配置锁定状态";
    for line in std::str::from_utf8(&output.stdout)
        .map_err(|_| invalid)?
        .lines()
    {
        let (flags, name) = line.split_once(char::is_whitespace).ok_or(invalid)?;
        if flags.len() < 5
            || !flags
                .bytes()
                .all(|b| b == b'-' || b.is_ascii_alphanumeric())
            || (!flags.contains('-') && !flags.contains('i'))
            || !pending.remove(Path::new(name.trim_start()))
        {
            return Err(invalid.into());
        }
        locked |= flags.contains('i');
    }
    if !pending.is_empty() {
        return Err(invalid.into());
    }
    Ok(locked)
}

pub fn restore_lock<T>(locked: bool, result: Result<T, String>) -> Result<T, String> {
    match protect(locked) {
        Ok(()) => result,
        Err(e) => {
            let reason = if locked {
                "重新锁定失败"
            } else {
                "恢复解锁失败"
            };
            match result {
                Ok(_) => Err(format!("{reason}：{e}")),
                Err(original) => Err(format!("{original}；{reason}：{e}")),
            }
        }
    }
}

pub fn with_unlocked<T>(
    root: &Path,
    write: impl FnOnce() -> Result<T, String>,
) -> Result<T, String> {
    let locked = effective_lock(preference(root)?)?;
    let dir = PathBuf::from(crate::apply::config_dir());
    let result = protect_files(false, false, &dir).and_then(|_| write());
    if locked {
        if let Err(e) = protect_files(true, false, &dir) {
            return Err(match result {
                Ok(_) => format!("重新锁定失败：{e}"),
                Err(reason) => format!("{reason}；重新锁定失败：{e}"),
            });
        }
    }
    result
}

#[cfg(test)]
mod tests {
    use super::*;
    #[test]
    fn lock_preference_distinguishes_missing_from_invalid() {
        let root = std::env::temp_dir().join(format!("ecl-lock-{}", std::process::id()));
        fs::create_dir(&root).unwrap();
        let path = root.join("thermal_lock");
        assert_eq!(preference(&root).unwrap(), None);
        for (value, locked) in [("1\n", true), ("0\n", false)] {
            fs::write(&path, value).unwrap();
            assert_eq!(preference(&root).unwrap(), Some(locked));
        }
        fs::write(&path, "invalid").unwrap();
        assert!(preference(&root).is_err());
        fs::remove_dir_all(root).unwrap();
    }

    #[test]
    fn regular_files_only() {
        let root = std::env::temp_dir().join(format!("ecl-check-{}", std::process::id()));
        fs::create_dir(&root).unwrap();
        let p = root.join("thermal-normal.conf");
        replace(&p, b"before", 0o600).unwrap();
        replace(&p, b"after", 0o600).unwrap();
        fs::write(root.join("extra.bin"), b"other").unwrap();
        assert_eq!(managed(&root).unwrap(), vec![p.clone()]);
        let link = root.join("thermal-link.conf");
        std::os::unix::fs::symlink(&p, &link).unwrap();
        assert!(replace(&link, b"wrong", 0o600).is_err());
        assert!(managed(&root).is_err());
        assert_eq!(fs::read(p).unwrap(), b"after");
        fs::remove_dir_all(root).unwrap();
    }
}
