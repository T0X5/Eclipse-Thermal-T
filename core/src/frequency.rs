use serde_json::{json, Value};
use std::fs;
use std::path::Path;

fn read(p: impl AsRef<Path>) -> String {
    fs::read_to_string(p).unwrap_or_default()
}
fn field_in_section(text: &str, section_key: &str, field: &str) -> Option<String> {
    let mut active = false;
    for line in text.lines() {
        let trimmed = line.trim();
        if trimmed.starts_with('[') && trimmed.ends_with(']') {
            let section = &trimmed[1..trimmed.len() - 1];
            active = section.to_ascii_uppercase().contains(&section_key.to_ascii_uppercase());
            continue;
        }
        if active {
            let mut parts = trimmed.split_whitespace();
            let Some(key) = parts.next() else { continue };
            if key.eq_ignore_ascii_case(field) {
                if let Some(value) = parts.next() {
                    return Some(value.to_owned());
                }
            }
        }
    }
    None
}

fn official_ttj_sensor() -> Option<String> {
    let dir = crate::apply::factory_dir().ok()?;
    let decoded = |name: &str| {
        let bytes = fs::read(dir.join(name)).ok()?;
        let (lines, _) = crate::rules::decode_config(bytes)?;
        Some(lines.to_text())
    };
    decoded("thermal-nolimits.conf")
        .and_then(|text| field_in_section(&text, "DYNAMIC-TTJ", "sensor"))
        .or_else(|| {
            let normal = decoded("thermal-normal.conf")?;
            field_in_section(&normal, "BOOST_LIMIT", "sensor")
        })
}

fn digits(s: &str) -> bool {
    !s.is_empty() && s.bytes().all(|b| b.is_ascii_digit())
}

fn gpu_table(mtk: &str, qcom: &str) -> Vec<Value> {
    let table: Vec<_> = mtk
        .lines()
        .filter_map(|line| line.split_once("freq:"))
        .enumerate()
        .filter_map(|(idx, (_, tail))| {
            let freq: String = tail
                .trim_start()
                .chars()
                .take_while(char::is_ascii_digit)
                .collect();
            (!freq.is_empty()).then(|| json!({"idx":idx,"freq":freq}))
        })
        .collect();
    if !table.is_empty() {
        return table;
    }
    qcom.split_whitespace()
        .enumerate()
        .filter(|(_, f)| digits(f))
        .map(|(idx, freq)| json!({"idx":idx,"freq":freq}))
        .collect()
}

pub fn hardware() -> Value {
    let root = Path::new("/sys/devices/system/cpu");
    let mut policies = Vec::new();
    for entry in fs::read_dir(root.join("cpufreq"))
        .into_iter()
        .flatten()
        .flatten()
    {
        let name = entry.file_name();
        let Some(id) = name
            .to_str()
            .and_then(|s| s.strip_prefix("policy"))
            .and_then(|s| s.parse::<u32>().ok())
        else {
            continue;
        };
        let p = entry.path();
        let first = read(p.join("related_cpus"))
            .split_whitespace()
            .next()
            .and_then(|n| n.parse().ok())
            .unwrap_or(id);
        let max = read(p.join("cpuinfo_max_freq"))
            .trim()
            .parse::<u64>()
            .unwrap_or_default();
        let cores: Vec<_> = read(p.join("affected_cpus"))
            .split_whitespace()
            .filter_map(|n| n.parse::<u32>().ok())
            .collect();
        policies.push((first, max, cores));
    }
    if policies.is_empty() {
        policies.extend([0, 4, 7].map(|n| (n, 0, vec![])));
    }
    let by_max = policies.iter().all(|p| p.1 > 0);
    policies.sort_by_key(|p| (if by_max { p.1 } else { 0 }, p.0));
    let mut clusters = Vec::new();
    let mut cores = json!({});
    let mut lists = json!({});
    for (n, _, members) in policies {
        let cpu = format!("cpu{n}");
        let raw = read(
            root.join(&cpu)
                .join("cpufreq/scaling_available_frequencies"),
        );
        lists[&cpu] = json!(raw
            .split_whitespace()
            .rev()
            .filter(|s| digits(s))
            .collect::<Vec<_>>());
        cores[&cpu] = json!(members);
        clusters.push(cpu);
    }
    lists["gpu"] = json!(gpu_table(
        &read("/proc/gpufreqv2/stack_working_opp_table"),
        &read("/sys/class/kgsl/kgsl-3d0/devfreq/available_frequencies")
    ));
    let ttj_available = Path::new("/sys/class/thermal/thermal_message/dynamic_tj").exists();
    let ttj_sensor = official_ttj_sensor();
    json!({"clusters":clusters,"cores":cores,"lists":lists,"ttjAvailable":ttj_available,"ttjSensor":ttj_sensor})
}

pub fn matches_scene(name: &str, scene: &str) -> bool {
    let name = name.to_ascii_lowercase();
    let category = if name.contains("nolimits") {
        "bench"
    } else if ["game", "xingtie", "yuanshen", "highfps", "extreme"]
        .iter()
        .any(|key| name.contains(key))
    {
        "game"
    } else {
        "daily"
    };
    scene == "all" || scene == category
}

#[derive(Default)]
pub(crate) struct Rule {
    section: String,
    device: Option<String>,
    trig: String,
    clr: String,
    target: String,
    sensor: Option<String>,
}

fn number(v: &Value, error: String) -> Result<String, String> {
    if let Some(n) = v.as_u64() {
        return Ok(n.to_string());
    }
    let s = v.as_str().unwrap_or("").trim();
    if !digits(s) || s.parse::<u64>().is_err() {
        return Err(error);
    }
    Ok(s.to_owned())
}

fn rules(req: &Value) -> Result<Vec<Rule>, String> {
    let mut out = Vec::new();
    let conf = req["conf"].as_object().ok_or("频率配置格式无效")?;
    for (dev, tiers) in conf {
        if tiers.is_null() {
            continue;
        }
        let section = match dev.as_str() {
            "gpu" => "MONITOR-GPU".to_string(),
            "boost" => "BOOST_LIMIT".to_string(),
            _ => {
                let n = dev
                    .strip_prefix("cpu")
                    .filter(|n| digits(n) && n.parse::<u32>().is_ok())
                    .ok_or("无效的 CPU 簇")?;
                format!("SS-CPU{n}")
            }
        };
        let tiers = tiers
            .as_array()
            .filter(|ts| !ts.is_empty())
            .ok_or("档位格式无效")?;
        let mut rule = Rule {
            section,
            ..Default::default()
        };
        for (i, t) in tiers.iter().enumerate() {
            let label = format!("{dev} 第 {} 档", i + 1);
            if i > 0 {
                rule.trig.push('\t');
                rule.clr.push('\t');
                rule.target.push('\t');
            }
            rule.trig
                .push_str(&number(&t["trig"], format!("{label}：触发温度需为数字"))?);
            rule.clr
                .push_str(&number(&t["clr"], format!("{label}：结束温度需为数字"))?);
            if t["target"] == "" || t["target"].is_null() {
                return Err(format!("{label}：请选择限制频率"));
            }
            let val = number(&t["target"], format!("{label}：限制值格式无效"))?;
            if dev == "boost" && !matches!(val.as_str(), "0" | "1") {
                return Err(format!("{label}：Boost 限制仅可为 0 或 1"));
            }
            rule.target.push_str(&val);
        }
        out.push(rule);
    }
    let ccc = &req["ccc"];
    if !ccc.is_null() {
        let mut cores = Vec::new();
        for core in ccc["cores"]
            .as_array()
            .filter(|a| !a.is_empty())
            .ok_or("锁核：请选择核心")?
        {
            cores.push(
                core.as_u64()
                    .filter(|n| *n <= u32::MAX as u64)
                    .ok_or("锁核：核心编号无效")?,
            );
        }
        cores.sort_unstable();
        cores.dedup();
        out.push(Rule {
            section: "MONITOR-CCC".into(),
            sensor: None,
            device: Some(
                cores
                    .iter()
                    .map(|n| format!("hotplug_cpu{n}"))
                    .collect::<Vec<_>>()
                    .join("+"),
            ),
            trig: number(&ccc["trig"], "锁核：触发温度需为数字".into())?,
            clr: number(&ccc["clr"], "锁核：结束温度需为数字".into())?,
            target: vec!["1"; cores.len()].join("+"),
        });
    }
    if let Some(ttj) = req.get("ttj").and_then(Value::as_u64) {
        if !(60..=105).contains(&ttj) || !(ttj - 60).is_multiple_of(5) {
            return Err("TTJ 温度必须在 60–105°C 范围内且以 5°C 为步进".into());
        }
        let sensor = official_ttj_sensor().ok_or("未能从官方 thermal-nolimits.conf 的 DYNAMIC-TTJ 或 thermal-normal.conf 的 BOOST_LIMIT 读取 sensor")?;
        out.push(Rule {
            section: "MONITOR-DYNAMIC-TTJ".into(),
            sensor: Some(sensor.to_owned()),
            trig: "10000".into(),
            clr: "8000".into(),
            target: (ttj * 1000).to_string(),
            ..Default::default()
        });
    }
    if out.is_empty() {
        return Err("请至少选择一项限制".into());
    }
    Ok(out)
}

pub const SUPPORTED: [&str; 2] = ["cool", "pro"];

pub fn validate(req: &Value) -> Result<Vec<Rule>, String> {
    let mode = req["mode"].as_str().unwrap_or_default();
    let ttj_only = req.get("ttj").is_some() && req["conf"].as_object().is_none_or(|c| c.is_empty()) && req["ccc"].is_null();
    if !SUPPORTED.contains(&mode) && !ttj_only {
        return Err("当前模式不支持频率限制".into());
    }
    if !matches!(req["where"].as_str(), Some("sys" | "mod" | "both")) {
        return Err("保存位置无效".into());
    }
    if !matches!(
        req["scene"].as_str(),
        Some("all" | "daily" | "game" | "bench")
    ) {
        return Err("场景无效".into());
    }
    let file = req["file"].as_str().ok_or("缺少文件名参数")?;
    if !file.is_empty() && !crate::storage::valid(file) {
        return Err("文件名格式无效".into());
    }
    rules(req)
}

fn key(line: &str) -> &str {
    line.trim_start()
        .split([' ', '\t', '='])
        .next()
        .unwrap_or_default()
}
fn line(out: &mut String, s: &str) {
    out.push_str(s);
    out.push('\n');
}
fn field(out: &mut String, k: &str, v: &str) {
    out.push_str(k);
    out.push('\t');
    line(out, v);
}

fn tier_tag(name: &str) -> Option<&str> {
    for tag in ["MONITOR-GPU", "BOOST_LIMIT"] {
        if name.ends_with(tag) { return Some(tag); }
    }
    let tag = &name[name.rfind("SS-CPU")?..];
    digits(&tag[6..]).then_some(tag)
}

fn tier_rows(block: &[&str]) -> Option<Value> {
    let mut columns = [None, None, None];
    for row in &block[1..] {
        let Some(i) = ["trig", "clr", "target"].iter().position(|&k| k == key(row)) else { continue };
        if columns[i].is_some() { return None; }
        let parsed = crate::editor::parse_line(row);
        let values = match parsed["multi"]["items"].as_array() {
            Some(items) => items.iter().map(|v| v["val"].as_str()).collect::<Option<Vec<_>>>()?,
            None => vec![parsed["value"].as_str()?.trim()],
        };
        if values.is_empty() || values.iter().any(|v| v.parse::<i32>().is_err()) { return None; }
        columns[i] = Some(values.into_iter().map(str::to_owned).collect::<Vec<_>>());
    }
    let [Some(trig), Some(clr), Some(target)] = columns else { return None };
    if trig.len() != clr.len() || trig.len() != target.len() { return None; }
    Some(json!({"trig":trig,"clr":clr,"target":target}))
}

fn tier_index(lines: &[&str]) -> Value {
    let mut index = serde_json::Map::new();
    for block in lines.chunk_by(|_, next| !crate::text::is_sec_header(next)) {
        let Some(tag) = crate::text::section_name(block[0]).and_then(tier_tag) else { continue };
        let entry = index.entry(tag);
        entry.and_modify(|v| *v = Value::Null).or_insert_with(|| tier_rows(block).unwrap_or_default());
    }
    index.retain(|_, v| !v.is_null());
    Value::Object(index)
}

pub fn editable_tiers(text: &str) -> Value {
    tier_index(&text.lines().collect::<Vec<_>>())
}

fn emit(out: &mut String, block: &[&str], r: &Rule) {
    let has = |k: &str| block.iter().any(|s| key(s) == k);
    if r.section == "MONITOR-DYNAMIC-TTJ" {
        let mut target_written = false;
        for row in block {
            if key(row) == "target" {
                field(out, "target", &r.target);
                target_written = true;
            } else {
                line(out, row);
            }
        }
        if !target_written { field(out, "target", &r.target); }
        return;
    }
    let missing = |out: &mut String| {
        if !has("trig") {
            field(out, "trig", &r.trig);
        }
        if !has("clr") {
            field(out, "clr", &r.clr);
        }
    };
    let mut device_written = has("device");
    for s in block {
        match (key(s), r.device.as_deref()) {
            ("device", Some(d)) => field(out, "device", d),
            ("sensor", _) if r.sensor.is_some() => {
                field(out, "sensor", r.sensor.as_deref().unwrap());
            }
            ("sensor", Some(d)) if !device_written => {
                device_written = true;
                line(out, s);
                field(out, "device", d);
            }
            ("trig", _) => field(out, "trig", &r.trig),
            ("clr", _) => field(out, "clr", &r.clr),
            ("target", device) => {
                if let Some(d) = device.filter(|_| !device_written) {
                    field(out, "device", d);
                    device_written = true;
                }
                missing(out);
                field(out, "target", &r.target);
            }
            _ => line(out, s),
        }
    }
    if let Some(d) = r.device.as_deref().filter(|_| !device_written) {
        field(out, "device", d);
    }
    if !has("target") {
        missing(out);
        field(out, "target", &r.target);
    }
}

#[cfg(test)]
fn rewrite(text: &str, req: &Value) -> Result<(String, bool), String> {
    Ok(rewrite_rules(text, &rules(req)?))
}

pub fn rewrite_rules(text: &str, rules: &[Rule]) -> (String, bool) {
    let mut hit = false;
    let mut out = String::with_capacity(text.len());
    let mut ccc_seen = false;
    let lines: Vec<_> = text.lines().collect();
    let tiers = tier_index(&lines);
    for block in lines.chunk_by(|_, next| !crate::text::is_sec_header(next)) {
        let name = crate::text::section_name(block[0]);
        if let Some(r) = rules
            .iter()
            .find(|r| name.is_some_and(|n| n.ends_with(&r.section)) &&
                (r.device.is_some() || r.section == "MONITOR-DYNAMIC-TTJ" || tiers.get(&r.section).is_some()))
        {
            hit = true;
            ccc_seen |= r.device.is_some();
            emit(&mut out, block, r);
        } else {
            for s in block {
                line(&mut out, s);
            }
        }
    }
    if let Some(r) = rules.iter().find(|r| r.section == "MONITOR-DYNAMIC-TTJ") {
        if !text.to_ascii_uppercase().contains("[MONITOR-DYNAMIC-TTJ]") {
            line(&mut out, "\n[MONITOR-DYNAMIC-TTJ]");
            field(&mut out, "algo_type", "monitor");
            field(&mut out, "sensor", r.sensor.as_deref().unwrap_or(""));
            field(&mut out, "device", "dynamic_ttj");
            field(&mut out, "polling", "2000");
            field(&mut out, "trig", "10000");
            field(&mut out, "clr", "8000");
            field(&mut out, "target", &r.target);
            line(&mut out, "repeat 1");
            hit = true;
        }
    }
    if !ccc_seen {
        if let Some(r) = rules.iter().find(|r| r.device.is_some()) {
            line(
                &mut out,
                "\n[MONITOR-CCC]\nalgo_type\tmonitor\nsensor  battery",
            );
            field(&mut out, "device", r.device.as_deref().unwrap());
            field(&mut out, "polling", "10000");
            field(&mut out, "trig", &r.trig);
            field(&mut out, "clr", &r.clr);
            field(&mut out, "target", &r.target);
        }
    }
    if !hit && !rules.iter().any(|r| r.device.is_some()) {
        return (text.to_owned(), false);
    }
    if !text.ends_with('\n') && out.ends_with('\n') && hit {
        out.pop();
    }
    if text.contains("\r\n") {
        out = out.replace('\n', "\r\n");
    }
    (out, hit)
}

#[cfg(test)]
mod tests {
    use super::*;
    fn request() -> Value {
        json!({"mode":"cool","file":"","where":"both","scene":"daily","conf":{"cpu0":[{"trig":"15000","clr":"10000","target":"300"},{"trig":25000,"clr":20000,"target":200}]}})
    }
    #[test]
    fn scenes() {
        assert!(matches_scene("thermal-NORMAL.conf", "daily"));
        assert!(matches_scene("thermal-YuanShen.conf", "game"));
        assert!(matches_scene("game-nolimits.conf", "bench"));
        assert!(!matches_scene("game-nolimits.conf", "game"));
        assert!(!matches_scene("normal", "unknown"));
    }
    #[test]
    fn gpu() {
        assert_eq!(
            gpu_table("freq: 123,\nfreq: 90", "321")[1],
            json!({"idx":1,"freq":"90"})
        );
        assert_eq!(gpu_table("", "321 123")[0]["freq"], "321");
    }
    #[test]
    fn tiers() {
        let req = request();
        validate(&req).unwrap();
        let (s, hit) = rewrite("#a\n[SS-CPU0]\ntrig 3\nclr 2\ntarget=123\n[SS-CPU01]\nclr 3\n", &req).unwrap();
        assert!(hit);
        assert_eq!(s,"#a\n[SS-CPU0]\ntrig\t15000\t25000\nclr\t10000\t20000\ntarget\t300\t200\n[SS-CPU01]\nclr 3\n");
        assert_eq!(rewrite(&s, &req).unwrap().0, s);
    }
    #[test]
    fn skip_uneditable_tiers() {
        for body in ["target 1", "trig 1\nclr 2\ntarget 3 4", "trig 1\nclr x\ntarget 3",
            "trig 1\nclr 2\ntarget 3\ntarget 4", "trig 1\nclr 2\ntarget 3\n[P-SS-CPU0]\ntrig 1\nclr 2\ntarget 3"] {
            let text = format!("[SS-CPU0]\n{body}");
            assert_eq!(editable_tiers(&text), json!({}));
            assert_eq!(rewrite(&text, &request()).unwrap(), (text, false));
        }
    }

    #[test]
    fn mixed_file_only_updates_available_tiers() {
        let mut req = request();
        for id in ["gpu", "boost"] {
            req["conf"][id] = json!([{"trig":15000,"clr":10000,"target":1}]);
        }
        let text = "[SS-CPU0]\ntrig [1, 2]\nclr 0 1\ntarget 4 3\n[MONITOR-GPU]\ntarget 5\n";
        assert_eq!(editable_tiers(text)["SS-CPU0"]["trig"], json!(["1","2"]));
        let (updated, hit) = rewrite(text, &req).unwrap();
        assert!(hit && updated.ends_with("target\t300\t200\n[MONITOR-GPU]\ntarget 5\n"));
        assert!(!updated.contains("BOOST_LIMIT"));
    }

    #[test]
    fn ccc() {
        let req = json!({"conf":{},"ccc":{"cores":[7,4],"trig":"12","clr":"9"}});
        let (s, hit) = rewrite("[OTHER]\n", &req).unwrap();
        assert!(!hit);
        assert!(s.contains(
            "device\thotplug_cpu4+hotplug_cpu7\npolling\t10000\ntrig\t12\nclr\t9\ntarget\t1+1\n"
        ));
        assert_eq!(rewrite(&s, &req).unwrap(), (s, true));
        assert_eq!(
            rewrite("[MONITOR-CCC]\nsensor battery\ntarget 0", &req)
                .unwrap()
                .0,
            "[MONITOR-CCC]\nsensor battery\ndevice\thotplug_cpu4+hotplug_cpu7\ntrig\t12\nclr\t9\ntarget\t1+1"
        );
    }
    #[test]
    fn exact_section_and_newlines() {
        let req = request();
        let untouched = "# SS-CPU0\r\n[SS-CPU01]\r\ntarget 2";
        assert_eq!(
            rewrite(untouched, &req).unwrap(),
            (untouched.to_owned(), false)
        );
        let (updated, hit) = rewrite("  [SS-CPU0]\r\ntrig 3\r\nclr 2\r\n  target 123", &req).unwrap();
        assert!(hit && updated.ends_with("\r\ntarget\t300\t200"));
        assert_eq!(rewrite(&updated, &req).unwrap().0, updated);
    }
    #[test]
    fn invalid() {
        let mut req = request();
        req["conf"]["cpu0"][1]["target"] = json!("1\n2");
        assert!(validate(&req).is_err());
        let mut req = request();
        req["file"] = json!("../a.conf");
        assert!(validate(&req).is_err());
    }
    #[test]
    fn ttj_sensor_scans_past_other_fields_in_section() {
        let text = "[NOLIMITS-MONITOR-DYNAMIC-TTJ]\nalgo_type\tmonitor\ndevice\tdynamic_ttj\npolling\t2000\nsensor\tSENSOR_AFTER_FIELDS\n";
        assert_eq!(field_in_section(text, "DYNAMIC-TTJ", "sensor").as_deref(), Some("SENSOR_AFTER_FIELDS"));
    }

    #[test]
    fn ttj_sensor_prefers_nolimits_then_boost_limit() {
        let no = "[NOLIMITS-MONITOR-DYNAMIC-TTJ]\nalgo_type\tmonitor\nsensor\tSENSOR_FROM_NOLIMITS\ndevice\tdynamic_ttj\n";
        assert_eq!(field_in_section(no, "DYNAMIC-TTJ", "sensor").as_deref(), Some("SENSOR_FROM_NOLIMITS"));
        let normal = "[MONITOR-BOOST_LIMIT]\nalgo_type\tmonitor\nsensor\tSENSOR_FROM_BOOST\ndevice\tboost_limit\n";
        assert_eq!(field_in_section(normal, "BOOST_LIMIT", "sensor").as_deref(), Some("SENSOR_FROM_BOOST"));
    }

    #[test]
    fn ttj_rewrite_only_changes_existing_target() {
        let source = "[MONITOR-DYNAMIC-TTJ]\nalgo_type\tmonitor\nsensor\tMY_SENSOR\ndevice\tdynamic_ttj\npolling\t2000\ntrig\t10000\nclr\t8000\ntarget\t95000\nrepeat 1\n";
        let rule = Rule { section: "MONITOR-DYNAMIC-TTJ".into(), sensor: Some("OTHER".into()), target: "85000".into(), ..Default::default() };
        let (next, hit) = rewrite_rules(source, &[rule]);
        assert!(hit);
        assert!(next.contains("sensor\tMY_SENSOR"));
        assert!(next.contains("target\t85000"));
        assert!(!next.contains("target\t95000"));
        assert_eq!(next.matches("[MONITOR-DYNAMIC-TTJ]").count(), 1);
    }

    #[test]
    fn ttj_missing_section_appends_complete_block() {
        let rule = Rule { section: "MONITOR-DYNAMIC-TTJ".into(), sensor: Some("MY_SENSOR".into()), target: "105000".into(), ..Default::default() };
        let (next, hit) = rewrite_rules("[MONITOR-X]\ntarget\t1\n", &[rule]);
        assert!(hit);
        assert!(next.contains("[MONITOR-DYNAMIC-TTJ]"));
        assert!(next.contains("sensor\tMY_SENSOR"));
        assert!(next.contains("device\tdynamic_ttj"));
        assert!(next.contains("repeat 1"));
    }

}
