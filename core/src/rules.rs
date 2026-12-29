use crate::aes;
use crate::text::*;
use std::fs;
use std::path::Path;

const MAX_NUMS: usize = 64;
const MAX_SS_CPU: usize = 16;

const DEL_KW: &[&str] = &[
    "TEMP_STATE",
    "FLASH",
    "BCL",
    "BACKLIGHT",
    "PARALLEL-TO-SERIAL",
    "WIFI-LIMIT",
    "5GTO4G",
    "MODEM-LEVEL",
    "TORCH-LIMIT",
    "VOICE-LIMIT",
    "BCL-AWARE",
    "SPECIAL-CPU-LIMIT",
    "HBM-BACKLIGHT",
    "PA-LIMIT",
    "PA_LTE",
    "SIC-BAT",
    "HDR",
    "AUDIO-LEVEL",
    "CONNSYS_LIMIT",
    "CLOUD-GAME",
    "X7",
    "REVCHG-BCL",
];

/// 不改温度阈值的段（`BOOST_LIMIT` 除外）。
const EXC_KW: &[&str] = &[
    "GPU",
    "CPU",
    "APU",
    "LMH",
    "MONITOR-BAT",
    "SENSOR",
    "TTJ",
    "WIRELESS",
    "FORMULA",
    "SPECIAL_CPU_LIMIT",
    "TEMP_AWARE",
    "CPUSET",
    "SP",
    "WEIGHT",
    "IPA",
    "NPU",
    "xr_thermal_throttle",
    "pause_mode",
    "hotplug_mode",
    "TZMODE",
];

const GAME_KW: &[&str] = &[
    "game", "nolimits", "xingtie", "yuanshen", "highfps", "extreme",
];

const PERF_KW: &[&str] = &["per", "hp"];

const FREQ_SEC_KW: &[&str] = &[
    "CPU",
    "GPU",
    "APU",
    "NPU",
    "SP",
    "IPA-LOWER-LEVEL-LIMIT",
    "IPA-UPPER-LEVEL-LIMIT",
];

fn kw_match(kws: &[&str], text: &str) -> bool {
    kws.iter().any(|k| has_ci(text, k))
}

pub fn is_game_file(fname: &str) -> bool {
    kw_match(GAME_KW, fname)
}

pub fn is_perf_nongame(fname: &str) -> bool {
    kw_match(PERF_KW, fname) && !is_game_file(fname)
}

/// 返回 `Some(lines)` 替换该段, `None` 表示整段删除。
fn map_sections<F>(la: &Lines, mut on_section: F) -> Lines
where
    F: FnMut(&str, &[String]) -> Option<Vec<String>>,
{
    let mut out = Lines::new();
    let mut i = 0;
    while i < la.d.len() {
        if let Some(sec) = section_name(&la.d[i]) {
            let start = i;
            let mut end = i + 1;
            while end < la.d.len() && section_name(&la.d[end]).is_none() {
                end += 1;
            }
            let body = &la.d[start..end];
            if let Some(replacement) = on_section(sec, body) {
                out.d.extend(replacement);
            }
            i = end;
            continue;
        }
        out.d.push(la.d[i].clone());
        i += 1;
    }
    out
}

fn kv_key(line: &str) -> Option<&'static str> {
    let s = skip_ws(line);
    if s.starts_with("trig") {
        Some("trig")
    } else if s.starts_with("clr") {
        Some("clr")
    } else if s.starts_with("target") {
        Some("target")
    } else {
        None
    }
}

fn rewrite_kv<F>(body: &[String], value_of: F) -> Vec<String>
where
    F: Fn(&str) -> String,
{
    body.iter()
        .map(|line| match kv_key(line) {
            Some(k) => format!("{}{}\t{}\n", indent_of(line), k, value_of(k)),
            None => line.clone(),
        })
        .collect()
}

fn indent_of(line: &str) -> &str {
    let ind = get_indent(line).min(250);
    &line[..ind]
}

const CCC_KEEP_MAX_TRIG: i32 = 30000;

/// CCC 只保留低于 30℃ 的最低档；没有触发值时保留原段。
pub fn ccc_process(la: &mut Lines) {
    *la = map_sections(la, |sec, body| {
        if !has_ci(sec, "CCC") {
            return Some(body.to_vec());
        }

        let Some(trig) = body.iter().find(|l| skip_ws(l).starts_with("trig")) else {
            return Some(body.to_vec());
        };
        let nums = extract_numbers(trig, MAX_NUMS);
        let Some(min) = nums.iter().copied().min() else {
            return Some(body.to_vec());
        };
        if min >= CCC_KEEP_MAX_TRIG {
            return None;
        }
        let idx = nums.iter().position(|&v| v == min).unwrap_or(0);

        Some(
            body.iter()
                .map(|line| {
                    let s = skip_ws(line);
                    if !(s.starts_with("trig") || s.starts_with("clr") || s.starts_with("target")) {
                        return line.clone();
                    }
                    let key_len = s.find([' ', '\t']).unwrap_or(s.len());
                    let key = &s[..key_len];
                    let val = s[key_len..]
                        .split_whitespace()
                        .nth(idx)
                        .or_else(|| s[key_len..].split_whitespace().next())
                        .unwrap_or("");
                    format!("{}{}\t{}\n", indent_of(line), key, val)
                })
                .collect(),
        )
    });
}

pub fn process_base(la: &mut Lines) {
    let mut out = Lines::new();
    let mut in_proc = false;
    let total = la.d.len();
    let mut i = 0;

    while i < total {
        if let Some(sec) = section_name(&la.d[i]) {
            in_proc = false;

            if kw_match(DEL_KW, sec) {
                i += 1;
                while i < total && !is_sec_header(&la.d[i]) {
                    i += 1;
                }
                continue;
            }
            in_proc = !has_ci(sec, "CCC") && (!kw_match(EXC_KW, sec) || has_ci(sec, "BOOST_LIMIT"));
            out.d.push(la.d[i].clone());
            i += 1;
            continue;
        }

        if in_proc && skip_ws(&la.d[i]).starts_with("trig") {
            let nums = extract_numbers(&la.d[i], MAX_NUMS);
            let cnt = nums.len();
            let valid = !nums.is_empty() && nums.iter().all(|&v| v > 5000 && v < 60000);

            let mut clr_idx: Option<usize> = None;
            let mut j = i + 1;
            while j < total && j < i + 10 {
                if is_sec_header(&la.d[j]) {
                    break;
                }
                if skip_ws(&la.d[j]).starts_with("clr") {
                    clr_idx = Some(j);
                    break;
                }
                j += 1;
            }

            if valid {
                let tv: Vec<i32> = (0..cnt).map(|k| 60000 + k as i32 * 1000).collect();
                out.d.push(fmt_vals("trig", &tv) + "\n");
            } else {
                out.d.push(la.d[i].clone());
            }

            let body_end = clr_idx.unwrap_or(i + 1);
            out.d.extend_from_slice(&la.d[i + 1..body_end]);

            if let Some(ci) = clr_idx {
                if valid {
                    let cv: Vec<i32> = (0..cnt).map(|k| 57000 + k as i32 * 1000).collect();
                    out.d.push(fmt_vals("clr", &cv) + "\n");
                } else {
                    out.d.push(la.d[ci].clone());
                }
                i = ci + 1;
            } else {
                i += 1;
            }
            continue;
        }

        out.d.push(la.d[i].clone());
        i += 1;
    }

    *la = out;
}

pub fn policy_process(la: &mut Lines, fname: &str, ultimate: bool) {
    let is_game = is_game_file(fname);
    let mut out = Lines::new();
    let mut in_sec = false;
    let mut in_sp = false;
    let total = la.d.len();
    let mut i = 0;

    while i < total {
        if let Some(sec) = section_name(&la.d[i]) {
            in_sec = false;
            if kw_match(FREQ_SEC_KW, sec) {
                if ultimate {
                    i += 1;
                    while i < total && !is_sec_header(&la.d[i]) {
                        i += 1;
                    }
                    continue;
                }
                in_sec = true;
                in_sp = has_ci(sec, "SP");
            }
            out.d.push(la.d[i].clone());
            i += 1;
            continue;
        }

        if in_sec {
            let line = &la.d[i];
            out.d.push(match kv_key(line) {
                Some("trig") if is_game && !in_sp => "trig\t60000\n".into(),
                Some("clr") if is_game && !in_sp => "clr\t57000\n".into(),
                Some(_) => keep_first_value(line),
                None => line.clone(),
            });
            i += 1;
            continue;
        }

        out.d.push(la.d[i].clone());
        i += 1;
    }

    *la = out;
}

#[derive(Clone, Copy)]
pub struct ChgProfile {
    pub trig: [i32; 9],
    pub clr: [i32; 9],
    pub target: [i32; 9],
}

const fn prof(t: [i32; 9], c: [i32; 9], g: [i32; 9]) -> ChgProfile {
    ChgProfile {
        trig: t,
        clr: c,
        target: g,
    }
}

const CHG_PROFILES: [ChgProfile; 3] = [
    prof(
        [
            37000, 40000, 41000, 42000, 43000, 44000, 45000, 46000, 47000,
        ],
        [
            35000, 39000, 40000, 41000, 42000, 43000, 44000, 45000, 46000,
        ],
        [201, 302, 403, 503, 604, 804, 1006, 1208, 1410],
    ),
    prof(
        [
            37000, 40000, 41000, 42000, 43000, 44000, 45000, 46000, 47000,
        ],
        [
            35000, 39000, 40000, 41000, 42000, 43000, 44000, 45000, 46000,
        ],
        [100, 201, 301, 402, 502, 703, 805, 1006, 1208],
    ),
    prof(
        [
            15000, 40000, 41000, 42000, 43000, 44000, 45000, 46000, 47000,
        ],
        [
            10000, 39000, 40000, 41000, 42000, 43000, 44000, 45000, 46000,
        ],
        [202, 404, 505, 606, 707, 808, 1010, 1212, 1414],
    ),
];

const WL_TRIG: [i32; 8] = [37000, 40000, 41000, 42000, 43000, 44000, 45000, 46000];
const WL_CLR: [i32; 8] = [35000, 39000, 40000, 41000, 42000, 43000, 44000, 45000];
const WL_TARGET: [i32; 8] = [201, 302, 403, 503, 604, 804, 1006, 1208];

fn chg_profile(game: bool, fast: bool) -> &'static ChgProfile {
    &CHG_PROFILES[if game { 2 } else { usize::from(fast) }]
}

pub struct MonitorBat {
    pub algo_type: String,
    pub sensor: String,
    pub device: String,
    pub polling: String,
}

fn split_kv(line: &str) -> (&str, &str) {
    let s = skip_ws(line);
    let kend = s.find([' ', '\t']).unwrap_or(s.len());
    let key = &s[..kend];
    let val = strip_trailing(skip_ws(&s[kend..]));
    (key, val)
}

pub fn load_monitor_bat(la: &Lines) -> MonitorBat {
    let mut lines = la.d.iter().peekable();
    while let Some(header) = lines.next() {
        let Some(sec) = section_name(header) else { continue };
        if !has_ci(sec, "MONITOR-BAT") && !has_ci(sec, "ECLIPSE-CHARGE-BAT") {
            continue;
        }
        let mut fields = [""; 4];
        while let Some(line) = lines.next_if(|line| section_name(line).is_none()) {
            let (k, v) = split_kv(line);
            match k {
                "algo_type" => fields[0] = v,
                "sensor" => fields[1] = v,
                "device" => fields[2] = v,
                "polling" => fields[3] = v,
                _ => {}
            }
        }
        if fields.iter().all(|v| !v.is_empty()) {
            let [algo_type, sensor, device, polling] = fields.map(String::from);
            return MonitorBat { algo_type, sensor, device, polling };
        }
    }
    MonitorBat {
        algo_type: "monitor".into(),
        sensor: "battery".into(),
        device: "battery".into(),
        polling: "2000".into(),
    }
}

fn append_charge_bat(out: &mut Lines, fname: &str, fast: bool, mb: &MonitorBat) {
    let p = chg_profile(is_game_file(fname), fast);
    out.d.push("[ECLIPSE-CHARGE-BAT]\n".to_string());
    out.d.push(format!("algo_type\t{}\n", mb.algo_type));
    out.d.push(format!("sensor\t{}\n", mb.sensor));
    out.d.push(format!("device\t{}\n", mb.device));
    out.d.push(format!("polling\t{}\n", mb.polling));
    out.d.push(fmt_vals("trig", &p.trig) + "\n");
    out.d.push(fmt_vals("clr", &p.clr) + "\n");
    out.d.push(fmt_vals("target", &p.target) + "\n");
}

pub fn chg_process(la: &mut Lines, fname: &str, fast: bool, mb: &MonitorBat) {
    let png = is_perf_nongame(fname);
    *la = map_sections(la, |sec, body| {
        if has_ci(sec, "MONITOR-BAT") || has_ci(sec, "ECLIPSE-CHARGE-BAT") {
            return None;
        }
        if !(has_ci(sec, "WIRELESS") || has_ci(sec, "SS-FAST")) {
            return Some(body.to_vec());
        }
        if png {
            return None;
        }
        Some(rewrite_kv(body, |k| {
            let vals: &[i32] = match k {
                "trig" => &WL_TRIG,
                "clr" => &WL_CLR,
                _ => &WL_TARGET,
            };
            vals.iter()
                .map(|v| v.to_string())
                .collect::<Vec<_>>()
                .join("\t")
        }))
    });

    if !png {
        ensure_trailing_blank(la);
        append_charge_bat(la, fname, fast, mb);
    }
}

pub fn boost_process(la: &mut Lines) {
    *la = map_sections(la, |sec, body| {
        if !has_ci(sec, "BOOST_LIMIT") {
            return Some(body.to_vec());
        }
        Some(
            body.iter()
                .map(|line| match kv_key(line) {
                    Some("trig") => format!("{}trig\t15000\n", indent_of(line)),
                    Some("clr") => format!("{}clr\t10000\n", indent_of(line)),
                    _ => line.clone(),
                })
                .collect(),
        )
    });
}

#[derive(Clone)]
pub struct SsCpuEntry {
    pub key: String,
    pub trig: String,
    pub clr: String,
    pub target: String,
}

#[derive(Default)]
pub struct SsCpuData {
    pub e: Vec<SsCpuEntry>,
}

/// 段名里的 `SS-CPU<N>` → N（缺数字视为 0）。
pub fn ss_cpu_no(sec: &str) -> Option<i32> {
    let p = find_ci(sec, "ss-cpu")?;
    let digits: String = sec[p + 6..]
        .chars()
        .take_while(|c| c.is_ascii_digit())
        .collect();
    Some(digits.parse().unwrap_or(0))
}

fn find_ss_cpu<'a>(sd: &'a SsCpuData, sec: &str) -> Option<&'a SsCpuEntry> {
    let no = ss_cpu_no(sec)?;
    let key = format!("SS-CPU{}", no);
    sd.e.iter().find(|e| e.key == key)
}

fn save_ss_entry(sd: &mut SsCpuData, sec: &str, t: &str, c: &str, v: &str) {
    if sd.e.len() >= MAX_SS_CPU {
        return;
    }
    let Some(no) = ss_cpu_no(sec) else { return };
    sd.e.push(SsCpuEntry {
        key: format!("SS-CPU{}", no),
        trig: t.to_string(),
        clr: c.to_string(),
        target: v.to_string(),
    });
}

pub fn load_ss_cpu(la: &Lines) -> SsCpuData {
    let mut sd = SsCpuData::default();
    let (mut csec, mut ct, mut cc, mut cv) =
        (String::new(), String::new(), String::new(), String::new());

    let flush = |sd: &mut SsCpuData, csec: &str, ct: &str, cc: &str, cv: &str| {
        if !csec.is_empty() && !ct.is_empty() && !cc.is_empty() && !cv.is_empty() {
            save_ss_entry(sd, csec, ct, cc, cv);
        }
    };

    for line in &la.d {
        if let Some(sec) = section_name(line) {
            flush(&mut sd, &csec, &ct, &cc, &cv);
            csec = sec.to_string();
            ct.clear();
            cc.clear();
            cv.clear();
            continue;
        }
        if csec.is_empty() {
            continue;
        }
        let (k, v) = split_kv(line);
        match k {
            "trig" => ct = v.to_string(),
            "clr" => cc = v.to_string(),
            "target" => cv = v.to_string(),
            _ => {}
        }
    }
    flush(&mut sd, &csec, &ct, &cc, &cv);
    sd
}

pub fn ss_cpu_overwrite(la: &mut Lines, sd: &SsCpuData) {
    *la = map_sections(la, |sec, body| {
        let Some(e) = find_ss_cpu(sd, sec) else {
            return Some(body.to_vec());
        };
        Some(rewrite_kv(body, |k| match k {
            "trig" => e.trig.clone(),
            "clr" => e.clr.clone(),
            _ => e.target.clone(),
        }))
    });
}

/// 缺少 BAT_SOC 时有意输出空配置，否则保留到最后一个 VIRTUAL-SENSOR 段。
pub fn danger_process(la: &mut Lines) {
    let Some(start) =
        la.d.iter()
            .position(|l| section_name(l).is_some_and(|s| has_ci(s, "BAT_SOC")))
    else {
        la.d.clear();
        return;
    };

    let last_vs = la.d[start + 1..]
        .iter()
        .rposition(|l| section_name(l).is_some_and(|s| has_ci(s, "VIRTUAL-SENSOR")))
        .map(|p| start + 1 + p);

    let end = match last_vs {
        None => la.d.len() - 1,
        Some(lv) => {
            let mut e = lv + 1;
            while e < la.d.len() && !is_sec_header(&la.d[e]) {
                e += 1;
            }
            e - 1
        }
    };
    la.d = la.d[start..=end].to_vec();
}

pub fn decode_config(bytes: Vec<u8>) -> Option<(Lines, Option<usize>)> {
    let (plain, key) = if aes::is_conf_text(&bytes) {
        (bytes, None)
    } else {
        let (plain, key) = aes::decrypt_auto(&bytes)?;
        (plain, Some(key))
    };
    Some((Lines::from_text(&String::from_utf8_lossy(&plain)), key))
}

pub const MODES: [&str; 4] = ["cool", "pro", "extreme", "danger"];

pub const NORMAL: &str = "thermal-normal.conf";

pub fn prepare_base(lines: &mut Lines) {
    ccc_process(lines);
    process_base(lines);
}

pub fn process_mode(work: &mut Lines, name: &str, mode: &str, mb: &MonitorBat, sd: &SsCpuData) {
    if mode == "danger" {
        danger_process(work);
        return;
    }
    policy_process(work, name, mode == "extreme");
    chg_process(work, name, mode != "cool", mb);
    if mode != "extreme" && !is_game_file(name) {
        if mode == "cool" {
            boost_process(work);
        }
        if name != NORMAL {
            ss_cpu_overwrite(work, sd);
        }
    }
}

pub fn build_modes(in_dir: &Path, out_dir: &Path) -> Result<usize, String> {
    if !in_dir.join(NORMAL).exists() {
        return Err(format!("{}/{} 不存在", in_dir.display(), NORMAL));
    }
    let mut base = Vec::new();
    let mut counts = [0usize; aes::KEY_COUNT];
    for entry in fs::read_dir(in_dir).map_err(|e| e.to_string())? {
        let entry = entry.map_err(|e| e.to_string())?;
        let name = entry.file_name().to_string_lossy().into_owned();
        if !is_thermal_conf(&name) {
            continue;
        }
        let bytes = fs::read(entry.path()).map_err(|e| e.to_string())?;
        let Some((mut lines, key_idx)) = decode_config(bytes) else {
            continue;
        };
        if let Some(k) = key_idx {
            counts[k] += 1;
        }
        prepare_base(&mut lines);
        base.push((name, lines, key_idx));
    }
    if base.is_empty() {
        return Err("解密后没有得到任何配置文件".into());
    }

    let idx = base
        .iter()
        .position(|item| item.0 == NORMAL)
        .ok_or("thermal-normal.conf 解密失败")?;

    let mb = load_monitor_bat(&base[idx].1);
    let mut normal_pre = base[idx].1.clone();
    policy_process(&mut normal_pre, NORMAL, false);
    let sd = load_ss_cpu(&normal_pre);

    let fallback = usize::from(counts[1] > counts[0]);
    for mode in MODES {
        let dir = out_dir.join(mode);
        fs::create_dir_all(&dir).map_err(|e| e.to_string())?;

        for (name, lines, key_idx) in &base {
            let mut work = if name == NORMAL {
                normal_pre.clone()
            } else {
                lines.clone()
            };
            process_mode(&mut work, name, mode, &mb, &sd);
            let enc = aes::encrypt(work.to_text().as_bytes(), key_idx.unwrap_or(fallback));
            fs::write(dir.join(name), enc).map_err(|e| e.to_string())?;
        }

        fs::write(dir.join("files.ini"), format!("{}\n", mode)).map_err(|e| e.to_string())?;
    }

    Ok(base.len())
}

#[cfg(test)]
mod battery_tests {
    use super::*;

    #[test]
    fn missing_or_partial_uses_one_default_set() {
        for text in ["", "[MONITOR-BAT]\nalgo_type foo\nsensor other\ndevice custom\npolling \n[ECLIPSE-CHARGE-BAT]\npolling 500\n"] {
            let mut out = Lines::new();
            append_charge_bat(&mut out, NORMAL, false, &load_monitor_bat(&Lines::from_text(text)));
            assert!(out.to_text().starts_with("[ECLIPSE-CHARGE-BAT]\nalgo_type\tmonitor\nsensor\tbattery\ndevice\tbattery\npolling\t2000\n"));
        }
    }

    #[test]
    fn prefers_complete_section() {
        for section in ["MONITOR-BAT", "ECLIPSE-CHARGE-BAT"] {
            let text = format!("[MONITOR-BAT]\nsensor other\n[{section}]\nalgo_type a\nsensor b\ndevice c\npolling 500\n");
            let mb = load_monitor_bat(&Lines::from_text(&text));
            assert_eq!([mb.algo_type, mb.sensor, mb.device, mb.polling], ["a", "b", "c", "500"]);
        }
    }
}
