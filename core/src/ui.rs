use crate::storage::{self, valid};
use crate::{aes, apply, editor, frequency, list_conf_files, rules::MODES};
use serde_json::{json, Value};
use std::{
    fs,
    path::{Path, PathBuf},
    process::Command,
};
type Res<T> = Result<T, String>;
fn err(e: std::io::Error) -> String {
    e.to_string()
}
fn s<'a>(q: &'a Value, k: &str) -> &'a str {
    q[k].as_str().unwrap_or_default()
}
fn read(p: &Path) -> Res<Vec<u8>> {
    fs::read(p).map_err(|e| format!("{}: {e}", p.display()))
}
const CHG: &str = "thermal-chg-only.conf";
const CHARGE_SECTIONS: [&str; 3] = ["MONITOR-BAT", "SIC-BAT", "ECLIPSE-CHARGE-BAT"];

fn is_charge_section(section: &str) -> bool {
    let upper = section.to_ascii_uppercase();
    CHARGE_SECTIONS.iter().any(|needle| upper.contains(needle))
}
fn editable(file: &str, bytes: Vec<u8>) -> Option<(Vec<u8>, Option<usize>)> {
    if file == CHG && aes::is_conf_text(&bytes) {
        return Some((bytes, None));
    }
    aes::decrypt_auto(&bytes).map(|(text, key)| (text, Some(key)))
}
struct Context {
    root: PathBuf,
    sys: PathBuf,
    device: String,
    mode: String,
}
impl Context {
    fn new() -> Res<Self> {
        Ok(Self {
            root: std::env::var_os("ECLIPSE_DATA_DIR")
                .map(PathBuf::from)
                .filter(|p| p.is_absolute())
                .ok_or("应用数据目录不可用")?,
            sys: apply::config_dir().into(),
            device: crate::device(),
            mode: apply::current_mode().unwrap_or_default(),
        })
    }
    fn template(&self) -> Res<PathBuf> {
        if !MODES.contains(&self.mode.as_str()) || self.device.is_empty() {
            return Err("没有可用的本地模板".into());
        }
        Ok(self.root.join(&self.device).join(&self.mode))
    }
    fn source(&self, q: &Value) -> Res<PathBuf> {
        match s(q, "source") {
            "module" => self.template(),
            "config" => Ok(self.sys.clone()),
            _ => Err("来源无效".into()),
        }
    }
    fn save_key(&self, dir: &Path, file: &str, original: Option<usize>) -> Res<usize> {
        if file == CHG && (self.mode == "factory" || original.is_none()) {
            return aes::decrypt_auto(&read(&dir.join(crate::rules::NORMAL))?)
                .map(|(_, key)| key)
                .ok_or_else(|| "无法识别 thermal-normal.conf 的密钥，已取消保存".into());
        }
        original.ok_or_else(|| "无法识别配置密钥".into())
    }
    fn missing_templates(&self) -> Vec<String> {
        let base = self.root.join(&self.device);
        if self.device.is_empty()
            || self.device.starts_with('.')
            || self.device.contains('/')
            || base.is_symlink()
            || !base.is_dir()
        {
            return Vec::new();
        }
        let Ok(factory) = apply::factory_dir() else {
            return Vec::new();
        };
        let mut missing = Vec::new();
        for name in list_conf_files(&factory) {
            if !crate::text::is_thermal_conf(&name) {
                continue;
            }
            let mut gaps = MODES
                .into_iter()
                .filter(|mode| {
                    let dir = base.join(mode);
                    dir.is_symlink()
                        || !dir
                            .join(&name)
                            .symlink_metadata()
                            .is_ok_and(|m| m.is_file())
                })
                .peekable();
            if gaps.peek().is_some()
                && fs::read(factory.join(&name))
                    .ok()
                    .and_then(crate::rules::decode_config)
                    .is_some()
            {
                missing.extend(gaps.map(|mode| format!("{mode}/{name}")));
            }
        }
        missing
    }
    fn templates_ready(&self) -> bool {
        let base = self.root.join(&self.device);
        !self.device.is_empty()
            && !self.device.starts_with('.')
            && !self.device.contains('/')
            && !base.is_symlink()
            && MODES.iter().all(|mode| {
                let dir = base.join(mode);
                !dir.is_symlink()
                    && dir
                        .join("thermal-normal.conf")
                        .symlink_metadata()
                        .is_ok_and(|m| m.is_file())
            })
    }
    // 自动修复只发布临时目录中缺失的文件，绝不替换现有文件（包括并发编辑）。
    fn fill_templates(&self, stage: &str) -> Res<Value> {
        if !stage.starts_with(".new.")
            || stage.contains('/')
            || self.device.is_empty()
            || self.device.starts_with('.')
            || self.device.contains('/')
        {
            return Err("模板目录无效".into());
        }
        let src = self.root.join(stage);
        let dst = self.root.join(&self.device);
        if src.is_symlink() || dst.is_symlink() {
            return Err("模板目录不能是链接".into());
        }
        let mut additions = Vec::new();
        for mode in MODES {
            let from = src.join(mode);
            let to = dst.join(mode);
            if to.is_symlink() || !from.join("thermal-normal.conf").is_file() {
                return Err(format!("模板目录无效：{mode}"));
            }
            fs::create_dir_all(&to).map_err(err)?;
            for path in storage::managed(&from)? {
                let target = to.join(path.file_name().ok_or("模板名称无效")?);
                additions.push((path, target));
            }
        }
        // 最后补齐模式入口文件，意外中断时下次仍能触发补齐。
        additions.sort_by_key(|(_, target)| target.ends_with("thermal-normal.conf"));
        for (path, target) in additions {
            match fs::hard_link(&path, &target) {
                Ok(()) => (),
                Err(e)
                    if e.kind() == std::io::ErrorKind::AlreadyExists
                        && target.symlink_metadata().is_ok_and(|m| m.is_file()) => {}
                Err(e) => return Err(format!("无法补齐 {}：{e}", target.display())),
            }
        }
        if !self.templates_ready() {
            return Err("模板补齐未完成".into());
        }
        Ok(json!(true))
    }
    fn status(&self) -> Res<Value> {
        let locked = storage::effective_lock(storage::preference(&self.root)?)?;
        let ready = self.templates_ready();
        let files: Vec<_> = list_conf_files(&self.sys)
            .into_iter()
            .filter(|n| crate::text::is_thermal_conf(n))
            .collect();
        let mode = if files.is_empty() {
            "official"
        } else if matches!(self.mode.as_str(), "official" | "factory")
            || MODES.contains(&self.mode.as_str())
        {
            &self.mode
        } else {
            "none"
        };
        let edited = (MODES.contains(&mode) || mode == "factory")
            && !(if mode == "factory" {
                apply::factory_dir()
            } else {
                self.template()
            })
            .is_ok_and(|p| {
                list_conf_files(&p)
                    .into_iter()
                    .filter(|n| crate::text::is_thermal_conf(n))
                    .eq(files.iter().cloned())
                    && files.iter().all(|f| {
                        fs::read(p.join(f))
                            .is_ok_and(|a| fs::read(self.sys.join(f)).is_ok_and(|b| a == b))
                    })
            });
        let brightness = crate::brightness::status();
        let thermal_restore = locked || !apply::empty(&self.sys)?;
        Ok(json!({
            "needsRestore": thermal_restore || brightness["enabled"] == true,
            "thermalNeedsRestore": thermal_restore,
            "locked": locked, "ready": ready, "missingTemplates": self.missing_templates(),
            "device": self.device, "mode": mode, "edited": edited,
            "thermalBrightness": brightness,
        }))
    }
    fn lock(&self, change: Option<bool>) -> Res<Value> {
        let pref = self.root.join("thermal_lock");
        let saved = storage::preference(&self.root)?;
        let prior = storage::effective_lock(saved)?;
        let on = change.unwrap_or(prior);
        if change.is_some() {
            if let Err(e) = storage::protect(on) {
                return storage::restore_lock(prior, Err(e));
            }
        } else if saved.is_some() {
            return Ok(json!(on));
        }
        if let Err(e) = storage::replace(&pref, if on { b"1\n" } else { b"0\n" }, 0o600) {
            if change.is_some() {
                return storage::restore_lock(prior, Err(e));
            }
            return Err(e);
        }
        Ok(json!(on))
    }
    fn update(&self, q: &Value, freq: bool) -> Res<Value> {
        let file = s(q, "file");
        let scope = s(q, "where");
        if !matches!(scope, "sys" | "mod" | "both") || (!freq && file.is_empty()) {
            return Err("目标无效".into());
        }
        let plan = if freq {
            Some(frequency::validate(q)?)
        } else {
            None
        };
        let template = match scope {
            "sys" => None,
            _ => Some(self.template()?),
        };
        let data = if freq {
            None
        } else {
            let text = match q.get("rawText") {
                Some(Value::String(text))
                    if text.is_empty() || aes::is_conf_text(text.as_bytes()) =>
                {
                    text.clone()
                }
                Some(_) => {
                    return Err("请检查区域标题、换行和字符，仅支持原配置的 ASCII 文本".into())
                }
                None => editor::serialize(&q["doc"])?,
            };
            let src = self.source(q)?;
            let original = read(&src.join(file))?;
            let (before, idx) = editable(file, original).ok_or("源配置不可读，已取消保存")?;
            if let Some(expected) = q["expectedText"].as_str() {
                if before != expected.as_bytes() {
                    return Err("源配置已变更，请重新读取后再保存".into());
                }
            }
            let key = self.save_key(&src, file, idx)?;
            Some(aes::encrypt(text.as_bytes(), key))
        };
        let mut result = json!({"sys":null,"mod":null,"hit":0});
        let mut hit = 0;
        for (key, dir) in [
            ("sys", (scope != "mod").then_some(&self.sys)),
            ("mod", template.as_ref()),
        ] {
            let Some(dir) = dir else { continue };
            let sys = key == "sys";
            if !sys && !freq {
                fs::create_dir_all(dir).map_err(err)?;
            }
            let mut write = || -> Res<usize> {
                let mut written = Vec::new();
                let mut store = |path: PathBuf, bytes: &[u8]| -> Res<()> {
                    if fs::read(&path).ok().as_deref() == Some(bytes) {
                        return Ok(());
                    }
                    storage::replace(&path, bytes, if sys { 0o771 } else { 0o644 })?;
                    written.push(path);
                    Ok(())
                };
                if let Some(bytes) = &data {
                    store(dir.join(file), bytes)?;
                } else if let Some(rules) = &plan {
                    for name in list_conf_files(dir) {
                        if !valid(&name)
                            || !crate::text::is_thermal_conf(&name)
                            || if file.is_empty() {
                                !frequency::matches_scene(&name, s(q, "scene"))
                            } else {
                                name != file
                            }
                        {
                            continue;
                        }
                        let path = dir.join(&name);
                        let Some((plain, idx)) = editable(&name, read(&path)?) else {
                            continue;
                        };
                        let (next, found) =
                            frequency::rewrite_rules(&String::from_utf8_lossy(&plain), rules);
                        hit += usize::from(found);
                        if plain != next.as_bytes() {
                            let key = self.save_key(dir, &name, idx)?;
                            store(path, &aes::encrypt(next.as_bytes(), key))?;
                        }
                    }
                }
                storage::command("chown", &["root:system"], &written)?;
                if sys {
                    storage::command("restorecon", &["-F"], &written)?;
                }
                Ok(written.len())
            };
            let count = if sys {
                storage::with_unlocked(&self.root, write)?
            } else {
                write()?
            };
            result[key] = json!(count);
        }
        if result["sys"].as_u64().unwrap_or_default() > 0 && !apply::restart_thermald() {
            return Err("配置已写入，未确认温控服务完成重启，请刷新检查".into());
        }
        result["hit"] = json!(hit);
        Ok(result)
    }
    fn remove_charge_control(&self) -> Res<Value> {
        let dir = &self.sys;
        let mut changes: Vec<(PathBuf, Vec<u8>, Vec<u8>)> = Vec::new();
        let mut removed = 0usize;
        for path in storage::managed(dir)? {
            let Some(name) = path.file_name().and_then(|n| n.to_str()) else { continue };
            if !crate::text::is_thermal_conf(name) { continue; }
            let original = read(&path)?;
            let decoded = editable(name, original.clone()).or_else(|| {
                aes::is_conf_text(&original).then_some((original.clone(), None))
            });
            let (plain, key) = decoded
                .ok_or_else(|| format!("无法解密配置 {}，已取消操作", name))?;
            let text = String::from_utf8(plain).map_err(|_| format!("配置 {} 文本编码无效，已取消操作", name))?;
            let mut out = String::with_capacity(text.len());
            let mut removed_here = 0usize;
            let mut skip = false;
            for line in text.split_inclusive('\n') {
                if let Some(section) = crate::text::section_name(line) {
                    skip = is_charge_section(section);
                    if skip { removed_here += 1; }
                }
                if !skip { out.push_str(line); }
            }
            if removed_here == 0 { continue; }
            removed += removed_here;
            let next = if let Some(index) = key { aes::encrypt(out.as_bytes(), index) } else { out.into_bytes() };
            changes.push((path, original, next));
        }
        if changes.is_empty() {
            return Ok(json!({"files":0,"sections":0}));
        }
        let paths: Vec<_> = changes.iter().map(|(path, _, _)| path.clone()).collect();
        storage::with_unlocked(&self.root, || {
            let mut written: Vec<PathBuf> = Vec::new();
            for (path, _, next) in &changes {
                if let Err(error) = storage::replace(path, next, 0o771) {
                    let mut rollback_errors = Vec::new();
                    for (restore_path, original, _) in changes.iter().filter(|(p, _, _)| written.contains(p)) {
                        if let Err(e) = storage::replace(restore_path, original, 0o771) {
                            rollback_errors.push(e);
                        }
                    }
                    return Err(if rollback_errors.is_empty() {
                        format!("移除充电调控失败，已回滚：{error}")
                    } else {
                        format!("移除充电调控失败：{error}；回滚失败：{}", rollback_errors.join("；"))
                    });
                }
                written.push(path.clone());
            }
            if let Err(error) = storage::command("chown", &["root:system"], &paths)
                .and_then(|_| storage::command("restorecon", &["-F"], &paths))
            {
                let mut rollback_errors = Vec::new();
                for (path, original, _) in &changes {
                    if let Err(e) = storage::replace(path, original, 0o771) { rollback_errors.push(e); }
                }
                return Err(if rollback_errors.is_empty() {
                    format!("配置元数据更新失败，已回滚：{error}")
                } else {
                    format!("配置元数据更新失败：{error}；回滚失败：{}", rollback_errors.join("；"))
                });
            }
            Ok(())
        })?;
        if !apply::restart_thermald() {
            return Err("已移除充电调控，但未确认温控服务完成重启，请刷新检查".into());
        }
        Ok(json!({"files":changes.len(),"sections":removed}))
    }

    fn batch(&self, q: &Value) -> Res<Value> {
        let dst = PathBuf::from(s(q, "out"));
        let source = s(q, "src");
        let src = match source {
            "sys" => self.sys.clone(),
            "mod" => self.template()?,
            "ext" => PathBuf::from(s(q, "extDir")),
            _ => return Err("来源无效".into()),
        };
        if !src.is_absolute() || !dst.is_absolute() {
            return Err("目录必须是绝对路径".into());
        }
        if s(q, "src") == "ext"
            && src.is_dir()
            && dst.is_dir()
            && src.canonicalize().map_err(err)? == dst.canonicalize().map_err(err)?
        {
            return Err("输入目录与输出目录不能相同".into());
        }
        let mut logs = Vec::new();
        let mut ok = true;
        let mut run = |cmd: &str, input: &Path, out: &Path, m: Option<&str>| -> Res<()> {
            let mut c = Command::new(std::env::current_exe().map_err(err)?);
            c.arg(cmd).arg(input).arg(out);
            if let Some(mode) = m {
                c.arg(mode);
            }
            let r = c.output().map_err(err)?;
            ok &= r.status.success();
            for stream in [r.stdout, r.stderr] {
                logs.extend(String::from_utf8_lossy(&stream).lines().map(str::to_owned));
            }
            Ok(())
        };
        match s(q, "op") {
            "enc" => run("encdir", &src, &dst, None)?,
            "dec" if source == "mod" => {
                for mode in MODES {
                    let p = self.root.join(&self.device).join(mode);
                    if !p.is_dir() { continue; }
                    if s(q, "remode") == "official" {
                        run("decdir", &p, &dst.join(mode), None)?;
                    } else if [mode, "all"].contains(&s(q, "remode")) {
                        run("remode", &p, &dst.join(mode), Some(mode))?;
                    } else {
                        return Err("模板加工模式无效".into());
                    }
                }
            }
            "dec" => {
                run("decdir", &src, &dst, None)?;
                for mode in MODES {
                    if [mode, "all"].contains(&s(q, "remode")) {
                        run("remode", &src, &dst.join(mode), Some(mode))?
                    }
                }
            }
            _ => return Err("操作无效".into()),
        }
        if logs.is_empty() {
            return Err("没有可处理的配置模板".into());
        }
        Ok(json!({"lines":logs,"ok":ok}))
    }
    fn files(dir: &Path, scene: &str) -> Vec<String> {
        let mut names = list_conf_files(dir);
        names.retain(|f| {
            valid(f) && crate::text::is_thermal_conf(f) && frequency::matches_scene(f, scene)
        });
        names
    }
    fn handle(&self, q: &Value) -> Res<Value> {
        let file = s(q, "file");
        if !file.is_empty() && (!valid(file) || !crate::text::is_thermal_conf(file)) {
            return Err("文件名无效".into());
        }
        let op = s(q, "action");
        if matches!(
            op,
            "save" | "frequency" | "load" | "list" | "batch" | "inventory" | "openEditor"
        ) && (s(q, "mode") == "factory"
            || MODES.contains(&s(q, "mode"))
            || (matches!(op, "save" | "frequency") && !s(q, "mode").is_empty()))
            && self.mode != s(q, "mode")
        {
            return Err("模式已更改，请刷新".into());
        }
        match op {
            "status" => self.status(),
            "setThermalBrightness" => crate::brightness::set(
                &self.root,
                q["enabled"].as_bool().ok_or("未指定亮度开关状态")?,
            ),
            "fillTemplates" => self.fill_templates(s(q, "stage")),
            "removeChargeControl" => self.remove_charge_control(),
            "hardware" => Ok(frequency::hardware()),
            "lock" => self.lock(q["enabled"].as_bool()),
            "apply" => {
                let mode = s(q, "selected");
                apply::apply(&self.root, &self.device, mode)?;
                if q["withStatus"].as_bool() == Some(true) {
                    let next = Self {
                        root: self.root.clone(),
                        sys: self.sys.clone(),
                        device: self.device.clone(),
                        mode: apply::current_mode().unwrap_or_default(),
                    };
                    if next.mode != mode {
                        return Err("模式标识不匹配，请刷新检查".into());
                    }
                    let mut result = next.status()?;
                    let service = Command::new("getprop")
                        .arg("init.svc.mi_thermald")
                        .output()
                        .map_err(err)?;
                    result["service"] = json!(String::from_utf8_lossy(&service.stdout).trim());
                    return Ok(result);
                }
                Ok(json!(apply::current_mode()))
            }
            "list" => Ok(json!(Self::files(&self.source(q)?, s(q, "scene")))),
            "openEditor" => {
                let files = Self::files(&self.sys, "all");
                let Some(first) = files
                    .iter()
                    .find(|n| n.as_str() == "thermal-normal.conf")
                    .or_else(|| files.first())
                else {
                    return Ok(json!({}));
                };
                let mut result=self.handle(&json!({"action":"load","file":first,"source":"config","raw":true,"mode":self.mode}))?;
                result["file"] = json!(first);
                Ok(result)
            }
            "inventory" => {
                let scope = s(q, "where");
                if !matches!(scope, "both" | "sys" | "mod") {
                    return Err("目标无效".into());
                }
                let scene = s(q, "scene");
                let sys = if scope != "mod" {
                    Self::files(&self.sys, scene)
                } else {
                    vec![]
                };
                let module = if scope != "sys" {
                    Self::files(&self.template()?, scene)
                } else {
                    vec![]
                };
                let source = if sys.iter().any(|n| n == file) {
                    Some("config")
                } else if module.iter().any(|n| n == file) {
                    Some("module")
                } else {
                    None
                };
                let mut result = json!({"sys":sys,"mod":module});
                if let Some(src) = source {
                    result["loaded"] = self.handle(
                        &json!({"action":"load","source":src,"file":file,"mode":self.mode,"performance":true}),
                    )?;
                }
                Ok(result)
            }
            "load" if !file.is_empty() => {
                let bytes = read(&self.source(q)?.join(file))?;
                let plain = editable(file, bytes);
                if q["raw"].as_bool() == Some(true) {
                    let (contents, _) = plain.ok_or("配置不可读，已阻止覆盖")?;
                    return Ok(
                        json!({"rawText":String::from_utf8(contents).map_err(|_|"文本编码无效")?}),
                    );
                }
                let placeholder = plain.as_ref().is_none_or(|(v, _)| v.is_empty());
                let text = plain.map(|(v, _)| v).unwrap_or_default();
                let plain = String::from_utf8_lossy(&text);
                let mut doc = editor::parse(&plain);
                if q["performance"] == true {
                    doc["tiers"] = frequency::editable_tiers(&plain);
                }
                Ok(json!({"placeholder":placeholder,"doc":doc}))
            }
            "save" | "frequency" => self.update(q, op == "frequency"),
            "batch" => self.batch(q),
            _ => Err("请求无效".into()),
        }
    }
}
#[cfg(test)]
mod charge_section_tests {
    use super::is_charge_section;

    #[test]
    fn matches_battery_sections_with_prefix_and_case_variation() {
        for section in [
            "MONITOR-BAT",
            "SIC-BAT",
            "ECLIPSE-CHARGE-BAT",
            "CGAME-MONITOR-BAT",
            "CGAME-SIC-BAT",
            "cgame-monitor-bat-extra",
        ] {
            assert!(is_charge_section(section), "{section}");
        }
        assert!(!is_charge_section("MONITOR-GPU"));
    }
}

pub fn cli() -> i32 {
    let result = serde_json::from_reader(std::io::stdin().lock())
        .map_err(|e| e.to_string())
        .and_then(|q: Value| Context::new()?.handle(&q));
    match result {
        Ok(v) => {
            println!("{}", json!({"data":v}));
            0
        }
        Err(e) => {
            println!("{}", json!({"error":e}));
            1
        }
    }
}
pub fn boot() -> Result<(), String> {
    let c = Context::new()?;
    if c.sys.is_dir()
        && MODES.contains(&c.mode.as_str())
        && (!c.sys.join("thermal-normal.conf").is_file() || list_conf_files(&c.sys).len() < 10)
    {
        apply::repair(&c.root, &c.device, &c.mode)?
    }
    Ok(())
}

#[cfg(test)]
mod region_tests {
    use super::*;

    #[test]
    fn skip_all_map_configs_before_decoding() {
        let sys = std::env::temp_dir().join(format!("eclipse-region-{}", std::process::id()));
        fs::create_dir(&sys).unwrap();
        let ctx = Context { root: sys.clone(), sys, device: String::new(), mode: String::new() };
        for name in ["thermal-region-map.conf", "thermal-map.conf", "thermal-MaP-game.conf", "map.conf"] {
            fs::write(ctx.sys.join(name), [0xff]).unwrap();
        }
        assert!(list_conf_files(&ctx.sys).is_empty());
        assert_eq!(ctx.remove_charge_control().unwrap()["files"], 0);
        assert_eq!(fs::read_dir(&ctx.sys).unwrap().count(), 4);
        fs::write(ctx.sys.join("thermal-normal.conf"), [0xff]).unwrap();
        assert_eq!(list_conf_files(&ctx.sys), ["thermal-normal.conf"]);
        assert!(ctx.remove_charge_control().unwrap_err().contains("thermal-normal.conf"));
        fs::remove_dir_all(ctx.sys).unwrap();
    }
}
