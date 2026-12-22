use serde_json::{json, Value};
use std::fs;
use std::path::Path;

fn read(p: impl AsRef<Path>) -> String {
    fs::read_to_string(p).unwrap_or_default()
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
    json!({"clusters":clusters,"cores":cores,"lists":lists})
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
    if out.is_empty() {
        return Err("请至少选择一项限制".into());
    }
    Ok(out)
}

pub const SUPPORTED: [&str; 2] = ["cool", "pro"];

pub fn validate(req: &Value) -> Result<Vec<Rule>, String> {
    if !SUPPORTED.contains(&req["mode"].as_str().unwrap_or_default()) {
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

fn emit(out: &mut String, block: &[&str], r: &Rule) {
    let has = |k: &str| block.iter().any(|s| key(s) == k);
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
    for block in lines.chunk_by(|_, next| !crate::text::is_sec_header(next)) {
        let name = crate::text::section_name(block[0]);
        if let Some(r) = rules
            .iter()
            .find(|r| name.is_some_and(|n| n.ends_with(&r.section)))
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
        let (s, hit) = rewrite("#a\n[SS-CPU0]\ntarget=123\n[SS-CPU01]\nclr 3\n", &req).unwrap();
        assert!(hit);
        assert_eq!(s,"#a\n[SS-CPU0]\ntrig\t15000\t25000\nclr\t10000\t20000\ntarget\t300\t200\n[SS-CPU01]\nclr 3\n");
        assert_eq!(rewrite(&s, &req).unwrap().0, s);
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
        let (updated, hit) = rewrite("  [SS-CPU0]\r\n  target 123", &req).unwrap();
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
}
