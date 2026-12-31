#!/usr/bin/env python3
"""Generate a synthetic four-mode fixture (no proprietary Xiaomi files required).

Usage:
    python3 checks/make_fixture.py <output_dir> [--binary <eclipse_binary>]

The fixture layout is <output_dir>/<mode>/thermal-*.conf for cool, pro, extreme and danger,
matching what `eclipse build <factory_dir> <output_dir>` produces from synthetic factory inputs.
"""
import argparse
import os
from pathlib import Path
import shutil
import subprocess
import sys
import tempfile


def find_binary(explicit: str | None = None) -> Path:
    candidates = []
    if explicit:
        candidates.append(Path(explicit))
    if os.environ.get('ECLIPSE_TEST_BINARY'):
        candidates.append(Path(os.environ['ECLIPSE_TEST_BINARY']))
    candidates.append(Path('core/target/aarch64-unknown-linux-musl/release/eclipse'))
    candidates.append(Path('core/target/release/eclipse'))
    for candidate in candidates:
        resolved = candidate.resolve()
        if resolved.is_file() and os.access(resolved, os.X_OK):
            return resolved
    raise SystemExit(
        '找不到 eclipse 二进制，请先构建或用 --binary / ECLIPSE_TEST_BINARY 指定路径'
    )


def render_conf(sections: list[tuple[str, list[tuple[str, str]]]]) -> bytes:
    blocks = []
    for title, rows in sections:
        body = ''.join(f'{k}\t{v}\n' for k, v in rows)
        blocks.append(f'[{title}]\n{body}')
    return ('\n'.join(blocks) + '\n').encode('ascii')


def write_factory(factory: Path) -> None:
    factory.mkdir(parents=True, exist_ok=True)
    normal = render_conf([
        ('NORMAL-KEEP', [
            ('algo_type', 'monitor'), ('sensor', 'virtual'), ('device', 'normal'),
            ('polling', '1000'), ('trig', '45000'), ('clr', '42000'), ('target', '1'),
        ]),
        ('MONITOR-BAT', [
            ('algo_type', 'monitor'), ('sensor', 'battery'), ('device', 'battery'),
            ('polling', '2000'), ('trig', '35000,38000,42000'), ('clr', '33000,36000,40000'),
            ('target', '300,600,900'),
        ]),
        ('MONITOR-GPU', [
            ('trig', '50000,60000'), ('clr', '45000,55000'), ('target', '5,8'),
        ]),
        ('BOOST_LIMIT', [
            ('sensor', 'cpu-0'), ('trig', '85000'), ('clr', '80000'), ('target', '1'),
        ]),
        ('SS-CPU0', [
            ('trig', '48000'), ('clr', '45000'), ('target', '1800000'),
        ]),
        ('SS-CPU1', [
            ('trig', '49000'), ('clr', '46000'), ('target', '2000000'),
        ]),
        ('CCC-THROT', [
            ('trig', '10000,20000'), ('clr', '8000,18000'), ('target', '1,2'),
        ]),
        ('TEMP_STATE', [
            ('trig', '40000'), ('clr', '38000'), ('target', '1'),
        ]),
        ('FLASH', [
            ('trig', '38000'), ('clr', '35000'), ('target', '1'),
        ]),
        ('BAT_SOC', [
            ('algo_type', 'monitor'), ('sensor', 'battery'), ('device', 'battery'),
            ('polling', '2000'), ('trig', '20000'), ('clr', '15000'), ('target', '1'),
        ]),
        ('VIRTUAL-SENSOR-TAIL', [
            ('trig', '90000'), ('clr', '85000'), ('target', '1'),
        ]),
    ])
    (factory / 'thermal-normal.conf').write_bytes(normal)

    game = render_conf([
        ('GAME-CPU-LIMIT', [
            ('trig', '42000\t47000'), ('clr', '39000\t44000'), ('target', '1800000\t2200000'),
        ]),
        ('MONITOR-GPU', [
            ('trig', '52000,62000'), ('clr', '48000,58000'), ('target', '6,9'),
        ]),
    ])
    (factory / 'thermal-game.conf').write_bytes(game)

    perf = render_conf([
        ('PER-CPU-LIMIT', [
            ('trig', '40000'), ('clr', '37000'), ('target', '2000000'),
        ]),
        ('WIRELESS-CHG', [
            ('trig', '38000'), ('clr', '35000'), ('target', '500'),
        ]),
        ('SENSOR-KEEP', [
            ('trig', '60000'), ('clr', '55000'), ('target', '1'),
        ]),
    ])
    (factory / 'thermal-per.conf').write_bytes(perf)

    bench = render_conf([
        ('BENCH-CPU-KEEP', [
            ('trig', '65000'), ('clr', '60000'), ('target', '3000000'),
        ]),
    ])
    (factory / 'thermal-nolimits.conf').write_bytes(bench)

    # map files and non-thermal .conf files must be skipped by build.
    (factory / 'thermal-map.conf').write_bytes(b'[MAP]\ntrigger 1\n')
    (factory / 'unrelated.conf').write_bytes(b'[OTHER]\ntrigger 1\n')


def main(argv: list[str] | None = None) -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('output', type=Path, help='输出四模式 fixture 目录')
    parser.add_argument('--binary', default=None, help='eclipse 二进制路径')
    args = parser.parse_args(argv)
    binary = find_binary(args.binary)
    out = args.output.resolve()
    if out.exists():
        shutil.rmtree(out)
    with tempfile.TemporaryDirectory(prefix='eclipse-factory-') as td:
        factory = Path(td) / 'factory'
        write_factory(factory)
        subprocess.run([str(binary), 'build', str(factory), str(out)], check=True, timeout=30)
    for mode in ('cool', 'pro', 'extreme', 'danger'):
        assert (out / mode / 'thermal-normal.conf').is_file(), f'{mode} 缺少主配置'
        assert not (out / mode / 'thermal-map.conf').exists(), 'map 文件不应进入模板'
        assert not (out / mode / 'unrelated.conf').exists(), '非 thermal 文件不应进入模板'
    print(f'fixture ready: {out} (using {binary})', file=sys.stderr)


if __name__ == '__main__':
    main()
