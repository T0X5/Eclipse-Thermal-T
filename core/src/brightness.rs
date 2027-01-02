use crate::storage;
use roxmltree::{Document, ParsingOptions};
use serde_json::{json, Value};
use std::fs::{self, File};
use std::io::{self, ErrorKind};
use std::os::unix::fs::{fchown, DirBuilderExt, PermissionsExt};
use std::path::Path;

const COMMON: &str = "/product/etc/displayconfig/common_multi_factor_thermal_brightness_control.xml";
const DIRECTORY: &str = "/data/system/displayconfig";
const CLOUD: &str = "cloud_multi_factor_thermal_brightness_control.xml";
const MAX_XML: u64 = 1024 * 1024;
const LIMIT: &str = "10000";
type Res<T> = Result<T, String>;

// Replace only the original text spans, preserving comments, indentation, line endings and attributes.
fn render(xml: &str) -> Res<(String, usize)> {
    let options = ParsingOptions { nodes_limit: 100_000, ..Default::default() };
    let doc = Document::parse_with_options(xml, options).map_err(|e| format!("亮度 XML 无效：{e}"))?;
    if doc.root_element().tag_name().name() != "thermal-brightness-config" {
        return Err("此机型的亮度配置格式不受支持".into());
    }
    let mut out = String::with_capacity(xml.len());
    let mut cursor = 0;
    let mut count = 0;
    for nit in doc.descendants().filter(|n| n.is_element() && n.tag_name().name() == "nit") {
        let invalid = "亮度配置含有无效的 nit 数值";
        let text = nit.first_child().filter(|n| n.is_text() && n.next_sibling().is_none()).ok_or(invalid)?;
        let range = text.range();
        let raw = xml.get(range.clone()).ok_or(invalid)?;
        let number = raw.trim();
        if !number.parse::<f64>().is_ok_and(f64::is_finite) || text.text().map(str::trim) != Some(number) {
            return Err(invalid.into());
        }
        let start = range.start + raw.len() - raw.trim_start().len();
        out.push_str(&xml[cursor..start]);
        out.push_str(LIMIT);
        cursor = start + number.len();
        count += 1;
    }
    if count == 0 {
        return Err("未找到可调整的 nit 节点".into());
    }
    out.push_str(&xml[cursor..]);
    if out.len() as u64 > MAX_XML {
        return Err("生成的亮度配置过大".into());
    }
    Ok((out, count))
}

fn read(path: &Path, limit: u64) -> Res<Option<String>> {
    match path.symlink_metadata() {
        Err(e) if e.kind() == ErrorKind::NotFound => Ok(None),
        Err(e) => Err(format!("无法检查亮度配置：{e}")),
        Ok(meta) if !meta.is_file() || meta.len() > limit => Err("亮度配置文件类型或大小异常".into()),
        Ok(_) => fs::read_to_string(path).map(Some).map_err(|e| format!("无法读取亮度配置：{e}")),
    }
}

fn system_file(path: &Path, file: &File) -> io::Result<()> {
    fchown(file, Some(1000), Some(1000))?;
    storage::command("/system/bin/restorecon", &["-F"], &[path.to_path_buf()]).map_err(io::Error::other)
}

struct Config<'a> {
    source: &'a Path,
    dir: &'a Path,
    prepare: fn(&Path, &File) -> io::Result<()>,
    lock: fn(&Path, bool) -> Res<()>,
}

struct Plan {
    enabled: bool,
    original: Option<String>,
    generated: String,
    count: usize,
}

impl Plan {
    fn info(&self) -> Value {
        json!({"enabled": self.enabled, "hasOriginal": self.original.is_some(), "count": self.count})
    }
}

impl Config<'_> {
    fn plan(&self) -> Res<Plan> {
        match self.dir.symlink_metadata() {
            Ok(meta) if !meta.is_dir() => return Err("显示配置目录无效".into()),
            Err(e) if e.kind() != ErrorKind::NotFound => return Err(format!("无法访问显示配置目录：{e}")),
            _ => {}
        }
        let current = read(&self.dir.join(CLOUD), MAX_XML)?;
        let source = read(self.source, MAX_XML)?.ok_or("本机未提供“thermal_brightness”xml文件")?;
        let (generated, count) = render(&source)?;
        let enabled = current.as_deref() == Some(&generated);
        Ok(Plan { enabled, original: current, generated, count })
    }

    fn active(&self) -> Res<bool> {
        if !self.dir.join(CLOUD).try_exists().map_err(|e| e.to_string())? {
            return Ok(false);
        }
        if !self.source.try_exists().map_err(|e| e.to_string())? {
            return Ok(false);
        }
        Ok(self.plan()?.enabled)
    }

    fn set(&self, enable: bool, locked: bool) -> Res<Value> {
        let mut plan = self.plan()?;
        if plan.enabled == enable {
            return Err("亮度配置已变化，请刷新后重试".into());
        }
        if !self.dir.try_exists().map_err(|e| e.to_string())? {
            fs::DirBuilder::new().mode(0o700).create(self.dir).map_err(|e| format!("无法建立显示配置目录：{e}"))?;
            let setup = File::open(self.dir).and_then(|dir| {
                (self.prepare)(self.dir, &dir)?;
                dir.set_permissions(fs::Permissions::from_mode(0o771))
            });
            if let Err(e) = setup {
                let _ = fs::remove_dir(self.dir);
                return Err(format!("显示配置目录权限设置失败：{e}"));
            }
        }
        let target = self.dir.join(CLOUD);
        let expected = plan.original.as_deref();
        let next = enable.then_some(plan.generated.as_str());
        let check_current = || -> io::Result<()> {
            if read(&target, MAX_XML).map_err(io::Error::other)?.as_deref() != expected {
                return Err(io::Error::other("云控文件已变化，已取消操作"));
            }
            Ok(())
        };
        if let Some(data) = next {
            storage::replace_prepared(&target, data.as_bytes(), 0o600, |temp, f| {
                (self.prepare)(temp, f)?;
                f.sync_all()?;
                check_current()
            })?;
        } else {
            check_current().map_err(|e| e.to_string())?;
            if locked { (self.lock)(&target, false)?; }
            if let Err(e) = check_current().and_then(|_| fs::remove_file(&target)) {
                if locked && self.active()? { (self.lock)(&target, true)?; }
                return Err(format!("移除亮度覆盖失败：{e}"));
            }
        }
        if read(&target, MAX_XML)?.as_deref() != next {
            return Err("亮度配置回读不一致，请刷新检查".into());
        }
        if enable && locked {
            (self.lock)(&target, true).map_err(|e| format!("亮度已写入，但锁定失败：{e}"))?;
        }
        plan.original = None;
        plan.enabled = enable;
        Ok(plan.info())
    }
}

fn device() -> Config<'static> {
    Config { source: Path::new(COMMON), dir: Path::new(DIRECTORY), prepare: system_file,
        lock: |p, on| storage::command("chattr", &[if on { "+i" } else { "-i" }], &[p.to_path_buf()]),
    }
}

pub fn status() -> Value {
    device().plan().map(|p| p.info()).unwrap_or_else(|e| json!({"error": e}))
}

pub fn set(root: &Path, enable: bool) -> Res<Value> {
    device().set(enable, storage::effective_lock(storage::preference(root)?)?)
}

pub fn managed_path() -> Res<Option<std::path::PathBuf>> {
    let config = device();
    Ok(config.active()?.then(|| config.dir.join(CLOUD)))
}

pub fn restore() -> Res<()> {
    let config = device();
    if config.active()? { config.set(false, false)?; }
    Ok(())
}

#[cfg(test)]
mod tests {
    use super::*;
    use std::os::unix::fs::symlink;

    const SOURCE: &str = "<thermal-brightness-config><nit>600</nit></thermal-brightness-config>";

    fn fixture(name: &str, test: impl FnOnce(Config<'_>)) {
        let base = std::env::temp_dir().join(format!("eclipse-display-{}-{name}", std::process::id()));
        fs::create_dir(&base).unwrap();
        let source = base.join("common.xml");
        fs::write(&source, SOURCE).unwrap();
        let dir = base.join("displayconfig");
        test(Config { source: &source, dir: &dir, prepare: |_, _| Ok(()), lock: |_, _| panic!("unexpected chattr") });
        fs::remove_dir_all(base).unwrap();
    }

    #[test]
    fn preserves_xml_except_numeric_text() {
        let xml = "<?xml version='1.0'?>\r\n<thermal-brightness-config><!-- <nit>90</nit> -->\r\n  <nit>\t350.0 </nit><nit>700</nit><nits>400</nits><min-inclusive>41</min-inclusive>\r\n</thermal-brightness-config>";
        let (result, count) = render(xml).unwrap();
        assert_eq!(count, 2);
        assert_eq!(result, xml.replace("350.0", LIMIT).replace("700", LIMIT));
        assert_eq!(render(&result).unwrap().0, result);
    }

    #[test]
    fn rejects_invalid_or_missing_fields() {
        for text in ["", "<config><nit>10</nit></config>", "<thermal-brightness-config/>",
            "<thermal-brightness-config><nit>7</nit><nit/></thermal-brightness-config>",
            "<thermal-brightness-config><nit>NaN</nit></thermal-brightness-config>",
            "<thermal-brightness-config><nit>4</nit>"] {
            assert!(render(text).is_err());
        }
    }

    #[test]
    fn no_previous_cloud_and_no_backup() {
        fixture("absent", |c| {
            assert!(!c.plan().unwrap().enabled);
            assert!(!c.dir.exists());
            assert_eq!(c.set(true, false).unwrap()["count"], 1);
            let path = c.dir.join(CLOUD);
            assert_eq!(fs::read_to_string(&path).unwrap(), SOURCE.replace("600", LIMIT));
            assert_eq!(fs::metadata(&path).unwrap().permissions().mode() & 0o777, 0o600);
            assert_eq!(fs::read_to_string(c.source).unwrap(), SOURCE);
            assert!(c.set(true, false).is_err());
            assert_eq!(fs::read_dir(c.dir).unwrap().count(), 1);
            assert!(c.plan().unwrap().enabled);
            c.set(false, false).unwrap();
            assert!(fs::read_dir(c.dir).unwrap().next().is_none());
        });
    }

    #[test]
    fn removes_only_generated_override() {
        fixture("restore", |c| {
            fs::create_dir(c.dir).unwrap();
            let old = SOURCE.replace("600", "1000000");
            let target = c.dir.join(CLOUD);
            let other = c.dir.join("display_cloud_backup.xml");
            fs::write(&other, "existing").unwrap();
            fs::write(&target, &old).unwrap();
            assert!(c.plan().unwrap().original.is_some());
            c.set(true, false).unwrap();
            assert_eq!(fs::read_to_string(&target).unwrap(), SOURCE.replace("600", LIMIT));
            c.set(false, false).unwrap();
            assert!(!target.exists());
            assert_eq!(fs::read_dir(c.dir).unwrap().count(), 1);
            assert_eq!(fs::read_to_string(other).unwrap(), "existing");
            assert!(!c.plan().unwrap().enabled);
        });
    }

    #[test]
    fn lock_tracks_generated_file() {
        use std::sync::atomic::{AtomicBool, Ordering};
        static LOCKED: AtomicBool = AtomicBool::new(false);
        fixture("lock", |mut c| {
            c.lock = |path, on| {
                assert_eq!(path.file_name().unwrap(), CLOUD);
                assert!(path.is_file());
                assert_ne!(LOCKED.swap(on, Ordering::SeqCst), on);
                Ok(())
            };
            assert!(!c.active().unwrap());
            c.set(true, true).unwrap();
            assert!(c.active().unwrap() && LOCKED.load(Ordering::SeqCst));
            c.set(false, true).unwrap();
            assert!(!c.active().unwrap() && !LOCKED.load(Ordering::SeqCst));
        });
    }

    #[test]
    fn cloud_update_is_not_overwritten_on_disable() {
        fixture("changed", |c| {
            c.set(true, false).unwrap();
            let path = c.dir.join(CLOUD);
            fs::write(&path, "new cloud file").unwrap();
            assert!(!c.plan().unwrap().enabled);
            assert!(c.set(false, false).is_err());
            assert_eq!(fs::read_to_string(&path).unwrap(), "new cloud file");
        });
    }

    #[test]
    fn failed_prepare_does_not_replace_cloud() {
        fixture("prepare", |mut c| {
            fs::create_dir(c.dir).unwrap();
            let target = c.dir.join(CLOUD);
            fs::write(&target, "old cloud").unwrap();
            c.prepare = |_, _| Err(io::Error::other("restorecon failed"));
            assert!(c.set(true, false).is_err());
            assert_eq!(fs::read_to_string(&target).unwrap(), "old cloud");
            assert!(!c.plan().unwrap().enabled);
        });
    }

    #[test]
    fn rejects_linked_target_and_invalid_source() {
        fixture("links", |c| {
            fs::create_dir(c.dir).unwrap();
            let target = c.dir.join(CLOUD);
            symlink(c.source, &target).unwrap();
            assert!(c.set(true, false).is_err());
            assert_eq!(fs::read_to_string(c.source).unwrap(), SOURCE);
            fs::remove_file(&target).unwrap();
            fs::write(c.source, "<invalid/>").unwrap();
            assert!(c.set(true, false).is_err());
            assert!(fs::read_dir(c.dir).unwrap().next().is_none());
        });
    }
}
