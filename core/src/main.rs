mod aes;
mod apply;
mod editor;
mod frequency;
mod rules;
mod storage;
mod text;
mod ui;

use std::fs;
use std::path::Path;
use std::process::{exit, Command};

fn main() {
    let args: Vec<String> = std::env::args().skip(1).collect();
    if args.is_empty() {
        usage();
        exit(2);
    }

    let code = match args[0].as_str() {
        "ui" => ui::cli(),
        "boot" => {
            if ui::boot().is_ok() {
                0
            } else {
                1
            }
        }
        "build" => cmd_build(&args[1..]),
        "decdir" => cmd_directory(&args[1..], false),
        "remode" => cmd_remode(&args[1..]),
        "encdir" => cmd_directory(&args[1..], true),
        "--help" | "-h" | "help" => {
            usage();
            0
        }
        other => {
            eprintln!("eclipse: 未知命令 '{}'", other);
            usage();
            2
        }
    };
    exit(code);
}

fn usage() {
    eprintln!(
        "用法:\n  \
         eclipse build <官方温控目录> <输出目录>\n  \
         eclipse decdir <in_dir> <out_dir>                批量解密目录\n  \
         eclipse encdir <in_dir> <out_dir>                批量加密目录\n  \
         eclipse remode <in_dir> <out_dir> <mode>        按指定模式重新加工\n  \
         eclipse ui | boot"
    );
}

fn cmd_build(args: &[String]) -> i32 {
    if args.len() != 2 {
        usage();
        return 2;
    }
    match rules::build_modes(Path::new(&args[0]), Path::new(&args[1])) {
        Ok(n) => {
            eprintln!("eclipse: 已处理 {} 个配置文件", n);
            0
        }
        Err(e) => {
            eprintln!("eclipse: {}", e);
            1
        }
    }
}

fn device() -> String {
    Command::new("getprop")
        .arg("ro.product.device")
        .output()
        .ok()
        .filter(|o| o.status.success())
        .map(|o| String::from_utf8_lossy(&o.stdout).trim().to_string())
        .unwrap_or_default()
}

fn list_conf_files(dir: &Path) -> Vec<String> {
    let mut v: Vec<String> = fs::read_dir(dir)
        .map(|it| {
            it.flatten()
                .filter(|e| e.file_type().is_ok_and(|t| t.is_file()))
                .filter_map(|e| e.file_name().into_string().ok())
                .filter(|n| n.ends_with(".conf"))
                .collect()
        })
        .unwrap_or_default();
    v.sort();
    v
}

fn cmd_directory(args: &[String], encrypt: bool) -> i32 {
    if args.len() != 2 {
        usage();
        return 2;
    }
    let (src, dst) = (Path::new(&args[0]), Path::new(&args[1]));
    if !src.is_dir() {
        eprintln!("eclipse: 源目录不存在: {}", src.display());
        return 1;
    }
    if fs::create_dir_all(dst).is_err() {
        eprintln!("eclipse: 无法创建输出目录: {}", dst.display());
        return 1;
    }

    if src.canonicalize().ok() == dst.canonicalize().ok() {
        eprintln!("输入目录与输出目录不能相同");
        return 1;
    }
    let names = list_conf_files(src);
    if names.is_empty() {
        eprintln!("eclipse: 源目录中没有 .conf 文件");
        return 1;
    }

    let default_key = if encrypt {
        names
            .iter()
            .take(8)
            .find_map(|name| {
                let bytes = fs::read(src.join(name)).ok()?;
                aes::decrypt_auto(&bytes).map(|(_, key)| key)
            })
            .unwrap_or(0)
    } else {
        0
    };
    let mut fail = 0usize;
    for name in &names {
        let bytes = match fs::read(src.join(name)) {
            Ok(b) => b,
            Err(e) => {
                eprintln!("eclipse: 读取 {} 失败: {}", name, e);
                fail += 1;
                continue;
            }
        };
        let (data, key) = match (encrypt, aes::decrypt_auto(&bytes)) {
            // 混合目录中已有的密文直接保留，避免二次加密。
            (true, Some((_, key))) => (bytes, key),
            (true, None) => (aes::encrypt(&bytes, default_key), default_key),
            (false, Some(result)) => result,
            (false, None) => {
                eprintln!("eclipse: {} 无法解密", name);
                fail += 1;
                continue;
            }
        };
        match storage::replace(&dst.join(name), &data, 0o600) {
            Ok(()) => println!("{}\tkey={}", name, key),
            Err(e) => {
                eprintln!("eclipse: 写入 {} 失败: {}", name, e);
                fail += 1;
            }
        }
    }
    let operation = if encrypt { "加密" } else { "解密" };
    eprintln!(
        "eclipse: {}完成 {} 个, 失败 {} 个",
        operation,
        names.len() - fail,
        fail
    );
    i32::from(fail != 0)
}

fn cmd_remode(args: &[String]) -> i32 {
    if args.len() != 3 {
        usage();
        return 2;
    }
    let (src, dst, mode) = (Path::new(&args[0]), Path::new(&args[1]), args[2].as_str());

    if !rules::MODES.contains(&mode) {
        eprintln!(
            "eclipse: 未知模式 '{}' (可选 cool/pro/extreme/danger)",
            mode
        );
        return 1;
    }
    if !src.is_dir() {
        eprintln!("eclipse: 源目录不存在: {}", src.display());
        return 1;
    }

    if dst.exists() && src.canonicalize().ok() == dst.canonicalize().ok() {
        eprintln!("输入目录与输出目录不能相同");
        return 1;
    }
    let mut base: Vec<(String, String)> = Vec::new();
    for name in list_conf_files(src) {
        let bytes = match fs::read(src.join(&name)) {
            Ok(b) => b,
            Err(e) => {
                eprintln!("eclipse: 读取 {} 失败: {}", name, e);
                return 1;
            }
        };
        // 解不开的跳过 (与 build 行为一致, 如 thermal-chg-only.conf)
        if let Some((plain, _)) = aes::decrypt_auto(&bytes) {
            base.push((name, String::from_utf8_lossy(&plain).into_owned()));
        }
    }
    if base.is_empty() {
        eprintln!("eclipse: 源目录中没有可处理的配置");
        return 1;
    }

    if fs::create_dir_all(dst).is_err() {
        eprintln!("eclipse: 无法创建输出目录: {}", dst.display());
        return 1;
    }

    let normal = rules::NORMAL;
    let Some(idx) = base.iter().position(|(n, _)| n == normal) else {
        eprintln!("eclipse: 缺少 {}", normal);
        return 1;
    };
    let normal_lines = text::Lines::from_text(&base[idx].1);
    let Some(mb) = rules::load_monitor_bat(&normal_lines) else {
        eprintln!("eclipse: MONITOR-BAT 段缺失或不完整");
        return 1;
    };
    let mut normal_pre = normal_lines;
    rules::policy_process(&mut normal_pre, normal, false);
    let sd = rules::load_ss_cpu(&normal_pre);

    let (mut ok, mut fail) = (0usize, 0usize);
    for (name, text) in &base {
        let mut work = text::Lines::from_text(text);
        rules::prepare_base(&mut work);
        rules::process_mode(&mut work, name, mode, &mb, &sd);

        if storage::replace(&dst.join(name), work.to_text().as_bytes(), 0o600).is_ok() {
            ok += 1;
        } else {
            eprintln!("eclipse: 写入 {} 失败", name);
            fail += 1;
        }
    }

    eprintln!(
        "eclipse: 已按 {} 模式加工 {} 个文件, 失败 {} 个",
        mode, ok, fail
    );
    if fail == 0 {
        0
    } else {
        1
    }
}
