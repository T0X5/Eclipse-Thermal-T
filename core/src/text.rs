#[derive(Clone, Default)]
pub struct Lines {
    pub d: Vec<String>,
}

impl Lines {
    pub fn new() -> Self {
        Lines { d: Vec::new() }
    }

    pub fn from_text(text: &str) -> Self {
        Lines {
            d: text.split_inclusive('\n').map(str::to_string).collect(),
        }
    }

    pub fn to_text(&self) -> String {
        self.d.concat()
    }
}

pub fn skip_ws(s: &str) -> &str {
    s.trim_start_matches([' ', '\t'])
}

pub fn get_indent(line: &str) -> usize {
    line.len() - skip_ws(line).len()
}

pub fn is_sec_header(line: &str) -> bool {
    skip_ws(line).starts_with('[')
}

pub fn section_name(line: &str) -> Option<&str> {
    let s = skip_ws(line);
    let rest = s.strip_prefix('[')?;
    let end = rest.find(']')?;
    Some(&rest[..end])
}

pub fn find_ci(hay: &str, needle: &str) -> Option<usize> {
    let h = hay.as_bytes();
    let n = needle.as_bytes();
    if n.is_empty() {
        return Some(0);
    }
    h.windows(n.len())
        .position(|part| part.eq_ignore_ascii_case(n))
}

pub fn has_ci(hay: &str, needle: &str) -> bool {
    find_ci(hay, needle).is_some()
}

/// 与 ASCII 字母、下划线相邻的数字不算独立数值。
pub fn extract_numbers(line: &str, max: usize) -> Vec<i32> {
    let b = line.as_bytes();
    let mut nums = Vec::new();
    let mut i = 0;
    while i < b.len() && nums.len() < max {
        if !b[i].is_ascii_digit() {
            i += 1;
            continue;
        }
        if i > 0 && (b[i - 1].is_ascii_alphanumeric() || b[i - 1] == b'_') {
            i += 1;
            continue;
        }
        let mut val: i32 = 0;
        while i < b.len() && b[i].is_ascii_digit() {
            val = val.wrapping_mul(10).wrapping_add((b[i] - b'0') as i32);
            i += 1;
        }
        if i < b.len() && (b[i].is_ascii_alphanumeric() || b[i] == b'_') {
            continue;
        }
        nums.push(val);
    }
    nums
}

pub fn fmt_vals(key: &str, vals: &[i32]) -> String {
    vals.iter().fold(String::from(key), |mut s, v| {
        s.push('\t');
        s.push_str(&v.to_string());
        s
    })
}

/// 缩进统一输出为空格，键与值之间用 `\t`。
pub fn keep_first_value(line: &str) -> String {
    let indent = get_indent(line);
    let s = &line[indent..];
    let kend = s.find([' ', '\t']).unwrap_or(s.len());
    let key = &s[..kend];
    let rest = skip_ws(&s[kend..]);
    let vend = rest.find([' ', '\t', '\n', '\r']).unwrap_or(rest.len());
    if vend > 0 {
        format!("{}{}\t{}\n", " ".repeat(indent), key, &rest[..vend])
    } else {
        let mut out = line.to_string();
        if !out.ends_with('\n') {
            out.push('\n');
        }
        out
    }
}

pub fn strip_trailing(s: &str) -> &str {
    s.trim_end_matches([' ', '\t', '\r', '\n'])
}

pub fn ensure_trailing_blank(la: &mut Lines) {
    while la
        .d
        .last()
        .is_some_and(|line| strip_trailing(line).is_empty())
    {
        la.d.pop();
    }
    if let Some(last) = la.d.last_mut() {
        if !last.ends_with('\n') {
            last.push('\n');
        }
    }
    la.d.push("\n".to_string());
}

pub fn is_thermal_conf(name: &str) -> bool {
    name.len() >= 12 && name.starts_with("thermal") && is_processable_conf(name)
}

pub fn is_processable_conf(name: &str) -> bool {
    name.ends_with(".conf") && !is_map_conf(name)
}

pub fn is_map_conf(name: &str) -> bool {
    name.as_bytes().last_chunk::<5>().is_some_and(|ext| ext.eq_ignore_ascii_case(b".conf"))
        && has_ci(name, "map")
}
