use serde_json::{json, Value};

// ECMAScript whitespace includes BOM, but not NEXT LINE.
fn ws(c: char) -> bool {
    c == '\u{feff}' || (c.is_whitespace() && c != '\u{85}')
}

fn split_multi(raw: &str) -> Option<Value> {
    let core = raw.trim_matches(ws);
    let bracketed = core.starts_with('[') && core.ends_with(']');
    let mut rest = if bracketed {
        &core[1..core.len() - 1]
    } else {
        core
    };
    let mut items = Vec::new();
    let mut seps = Vec::new();
    loop {
        let split = if bracketed {
            rest.find(',')
        } else {
            rest.find(ws)
        };
        let token = match split {
            Some(i) => rest[..i].trim_end_matches(ws),
            None => rest,
        };
        let val = token.trim_matches(ws);
        if val.is_empty() {
            return None;
        }
        items.push(json!({"raw": token, "val": val, "edited": false}));
        let Some(i) = split else { break };
        let next = rest[i + usize::from(bracketed)..].trim_start_matches(ws);
        seps.push(&rest[token.len()..rest.len() - next.len()]);
        rest = next;
    }
    let first = *seps.first()?;
    Some(json!({
        "pre": &raw[..raw.len() - raw.trim_start_matches(ws).len()],
        "post": &raw[raw.trim_end_matches(ws).len()..],
        "open": if bracketed { "[" } else { "" },
        "close": if bracketed { "]" } else { "" },
        "items": items, "seps": seps,
        "defaultSep": if bracketed { ", " } else { first }
    }))
}

pub(crate) fn parse_line(raw: &str) -> Value {
    let trimmed = raw.trim_start_matches(ws);
    let n = trimmed
        .bytes()
        .take_while(|b| b.is_ascii_alphanumeric() || matches!(*b, b'_' | b'-'))
        .count();
    let (key, tail) = trimmed.split_at(n);
    let value = tail.trim_start_matches(|c| ws(c) || c == '=');
    if n == 0 || tail.len() == value.len() {
        return json!({"kind":"raw", "raw":raw});
    }
    json!({"kind":"kv", "indent":&raw[..raw.len()-trimmed.len()], "key":key, "sep":&tail[..tail.len() - value.len()],
           "value":value, "multi":split_multi(value)})
}

pub fn parse(text: &str) -> Value {
    let eol = if text.contains("\r\n") { "\r\n" } else { "\n" };
    let body = text.strip_suffix(eol).unwrap_or(text);
    let mut sections = Vec::new();
    let mut title = None;
    let mut lines = Vec::new();
    for raw in body.split(eol).filter(|_| !body.is_empty()) {
        let header = raw
            .trim_matches(ws)
            .strip_prefix('[')
            .and_then(|s| s.strip_suffix(']'))
            .filter(|s| !s.is_empty() && !s.contains(['\n', '\r', '\u{2028}', '\u{2029}']));
        if header.is_some() {
            if title.is_some() || !lines.is_empty() {
                sections.push(json!({"title":title, "lines":lines}));
                lines.clear();
            }
            title = header;
        } else {
            lines.push(parse_line(raw));
        }
    }
    if title.is_some() || !lines.is_empty() {
        sections.push(json!({"title":title, "lines":lines}));
    }
    json!({"sections":sections, "eol":eol, "trailing":text.ends_with(eol)})
}

fn string<'a>(obj: &'a Value, key: &str) -> Result<&'a str, String> {
    obj[key]
        .as_str()
        .ok_or_else(|| format!("编辑器字符串字段无效: {key}"))
}

fn array<'a>(obj: &'a Value, key: &str) -> Result<&'a Vec<Value>, String> {
    obj[key]
        .as_array()
        .ok_or_else(|| format!("编辑器数组字段无效: {key}"))
}

fn join_multi(m: &Value, out: &mut String) -> Result<(), String> {
    out.push_str(string(m, "pre")?);
    out.push_str(string(m, "open")?);
    let seps = array(m, "seps")?;
    for (i, item) in array(m, "items")?.iter().enumerate() {
        if i > 0 {
            out.push_str(match seps.get(i - 1) {
                Some(sep) => sep.as_str().ok_or("多值分隔符无效")?,
                None => string(m, "defaultSep")?,
            });
        }
        let edited = item["edited"].as_bool().ok_or("编辑标记无效")?;
        out.push_str(string(item, if edited { "val" } else { "raw" })?);
    }
    out.push_str(string(m, "close")?);
    out.push_str(string(m, "post")?);
    Ok(())
}

pub fn serialize(doc: &Value) -> Result<String, String> {
    let eol = string(doc, "eol")?;
    if !matches!(eol, "\n" | "\r\n") {
        return Err("换行符无效".into());
    }
    let trailing = doc["trailing"].as_bool().ok_or("末尾换行标记无效")?;
    let mut out = Vec::new();
    for section in array(doc, "sections")? {
        match section.get("title") {
            Some(Value::Null) => (),
            Some(Value::String(title)) => out.push(format!("[{title}]")),
            _ => return Err("区域名无效".into()),
        }
        for line in array(section, "lines")? {
            match string(line, "kind")? {
                "raw" => out.push(string(line, "raw")?.to_owned()),
                "kv" => {
                    let mut row = line["indent"].as_str().unwrap_or_default().to_owned();
                    row.push_str(string(line, "key")?);
                    row.push_str(string(line, "sep")?);
                    if line["multi"].is_null() {
                        row.push_str(string(line, "value")?);
                    } else {
                        join_multi(&line["multi"], &mut row)?;
                    }
                    out.push(row);
                }
                _ => return Err("配置行类型无效".into()),
            }
        }
    }
    let mut text = out.join(eol);
    if trailing && !text.is_empty() {
        text.push_str(eol);
    }
    Ok(text)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn indented_fields() {
        let input = "[SS-CPU4]\n  trig  45000\n";
        let doc = parse(input);
        assert_eq!(doc["sections"][0]["lines"][0]["key"], "trig");
        assert_eq!(serialize(&doc).unwrap(), input);
    }
    #[test]
    fn preserves_layout() {
        for s in [
            "",
            "# header\n\n[s]\n[s]\nk=",
            "[a]\r\ntrig =\t1  2\t3 \r\n\r\n",
            "# 前言\n  raw line\n[a]\nx-y==[ 甲 ,\t乙,丙 ]  \n",
        ] {
            assert_eq!(serialize(&parse(s)).unwrap(), s);
        }
        assert_eq!(serialize(&parse(" [x] \n")).unwrap(), "[x]\n");
        assert_eq!(serialize(&parse("\n")).unwrap(), "");
    }

    #[test]
    fn edited_and_appended_values() {
        for (input, expected) in [
            ("k=[ 1 ,\t2,3 ] ", "k=[ 1 ,\t9,3 , 4] "),
            ("k=1\t 2  3  ", "k=1\t 9  3\t 4  "),
        ] {
            let mut doc = parse(input);
            let m = &mut doc["sections"][0]["lines"][0]["multi"];
            m["items"][1]["val"] = json!("9");
            m["items"][1]["edited"] = json!(true);
            m["items"]
                .as_array_mut()
                .unwrap()
                .push(json!({"edited":true,"val":"4"}));
            assert_eq!(serialize(&doc).unwrap(), expected);
        }
    }

    #[test]
    fn scalars_and_bad_docs() {
        for value in ["", "a,b", "[a b]", "[a, ,b]", "[a,]", "[a]"] {
            assert!(split_multi(value).is_none());
        }
        assert!(serialize(&Value::Null).is_err());
        let mut doc = parse("x=1 2");
        doc["sections"][0]["lines"][0]["multi"]["items"] = Value::Null;
        assert!(serialize(&doc).is_err());
    }
}
