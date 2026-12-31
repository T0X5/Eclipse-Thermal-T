"""Run from the project root with an optional four-mode fixture directory. No live writes.

Without an argument, a synthetic fixture is generated via checks/make_fixture.py.
Set ECLIPSE_TEST_BINARY to override the eclipse binary path.
"""
import json
import os
from pathlib import Path
import shutil
import subprocess
import sys
import tempfile

sys.path.insert(0, str(Path(__file__).resolve().parent))
from make_fixture import find_binary, main as build_fixture_main


def run_tests(fixture: Path, binary: Path) -> None:
    with tempfile.TemporaryDirectory() as td:
        root = Path(td)
        mod = root / 'Eclipse-thermal'
        sysdir = root / 'thermal/config'
        sysdir.mkdir(parents=True)
        shutil.copytree(fixture, mod/'dali')
        env = dict(os.environ, PATH=td+':/bin:/usr/bin', ECLIPSE_THERMAL=str(sysdir.parent), ECLIPSE_DATA_DIR=str(mod))
        for cmd, body in {'getprop':'if [ "$1" = ro.product.device ];then echo dali;else echo running;fi', 'pidof':'cat pid', 'setprop':'echo $$ > pid', 'chown':':', 'restorecon':':', 'chattr':'echo "$1" >> attrs'}.items():
            f=root/cmd
            f.write_text('#!/bin/sh\n'+body+'\n')
            f.chmod(0o755)
        lsattr=root/'lsattr'
        lsattr.write_text("""#!/bin/sh
    echo call >> lsattr-count
    for f in "$@"; do
        flags=--------------------
        if [ "${f##*/}" = "$LOCKED_FILE" ]; then flags=----i---------------; fi
        echo "$flags $f"
    done
    """)
        lsattr.chmod(0o755)
        env['LOCKED_FILE']=''
        (root/'pid').write_text('1')
        def ui(action,fail=False,**kwargs):
            p=subprocess.run([binary,'ui'],cwd=root,env=env,input=json.dumps(dict(action=action,**kwargs)).encode(),capture_output=True,timeout=12)
            res=json.loads(p.stdout)
            assert (p.returncode==1 and 'error' in res) if fail else p.returncode==0, res
            return res['error'] if fail else res.get('data')
        def files(p):return {f.name:f.read_bytes() for f in p.glob('thermal*.conf')}
        source=root/'mixed';source.mkdir()
        normal='thermal-normal.conf'
        chg='thermal-chg-only.conf'
        shutil.copy(fixture/'pro'/normal,source/normal)
        (source/chg).write_bytes(b'[VIRTUAL-SENSOR-TEST]\n')
        generated=root/'generated'
        subprocess.run([binary,'build',source,generated],check=True,timeout=12)
        for mode in ('cool','pro','extreme','danger'):
            assert set(files(generated/mode))=={normal,chg}
            assert (generated/mode/chg).stat().st_size>0
        other=sysdir/'untouched/foreign.conf'
        total=empty=0
        for mode in ('cool','extreme','danger','official','pro'):
            other.parent.mkdir();other.write_text('keep')
            (sysdir/'.stale').write_text('old')
            (sysdir/'thermal.current.ini').write_text('local_cool')
            (sysdir/'outside-link').symlink_to(root/'pid')
            if mode!='official':
                # Switching to custom modes refuses unmanaged files, subdirs and symlinks.
                before_names={p.name for p in sysdir.iterdir()}
                pid_before=(root/'pid').read_text()
                err=ui('apply',selected=mode,fail=True)
                assert '未管理项目' in err, err
                assert {p.name for p in sysdir.iterdir()}==before_names
                assert (sysdir/'untouched/foreign.conf').read_text()=='keep'
                assert (sysdir/'outside-link').is_symlink() and (root/'pid').read_text()==pid_before
                shutil.rmtree(sysdir/'untouched')
                (sysdir/'.stale').unlink()
                (sysdir/'outside-link').unlink()
                result=ui('apply',selected=mode,withStatus=True)
                assert not (sysdir/'thermal.current.ini').exists()
            else:
                # official restore unlocks and removes hidden files, subdirs and symlinks
                # without following symlink targets, while keeping map files.
                ui('lock',enabled=True)
                (sysdir/'thermal-map.conf').write_text('keep-map')
                (sysdir/'.extra').write_text('hidden')
                outside=root/'outside';outside.mkdir(exist_ok=True);(outside/'keep').write_text('keep')
                (sysdir/'link').symlink_to(outside,target_is_directory=True)
                (other.parent/'link').symlink_to(outside/'keep')
                lastpid=(root/'pid').read_text()
                result=ui('apply',selected='official',withStatus=True)
                assert result['mode']=='official' and result['service']=='running'
                assert sorted(p.name for p in sysdir.iterdir())==['thermal-map.conf']
                assert (sysdir/'thermal-map.conf').read_text()=='keep-map'
                assert not result['locked'] and not result['needsRestore']
                assert ui('status')['mode']=='official' and (mod/'thermal_lock').read_text().strip()=='0'
                assert (root/'attrs').read_text().splitlines()[-1]=='-i'
                assert not list(mod.glob('restore-*'))
                assert (outside/'keep').read_text()=='keep' and lastpid!=(root/'pid').read_text()
                print('OK: switch guard, official unlock/clear, map kept and symlink targets safe')
                (sysdir/'files.ini').write_text('official\n')
                assert ui('status')['needsRestore']
                (sysdir/'thermal-map.conf').unlink()
                result=ui('apply',selected='official',withStatus=True)
            assert result['mode']==mode and result['service']=='running' and not result['edited']
            assert not other.exists() and (root/'pid').is_file()
            assert not list(sysdir.parent.glob('.eclipse-rollback-*'))
            if mode!='official':assert {p.name for p in sysdir.iterdir()}==set(files(fixture/mode))|{'files.ini'}
            assert files(sysdir)==files(fixture/mode)
            for name,data in files(sysdir).items():
                args=dict(source='config',file=name,mode=mode)
                txt=ui('load',raw=True,**args)['rawText']
                if not txt:
                    assert mode=='danger'
                    empty+=1
                pid_before=(root/'pid').read_text()
                saved=ui('save',where='sys',rawText=txt,expectedText=txt,**args)
                assert saved['sys']==0 and (root/'pid').read_text()==pid_before, saved
                assert (sysdir/name).read_bytes()==data
                total+=1
        print('modes=5, roundtrip=',total,'placeholders=',empty)
        args=dict(source='config',file='thermal-normal.conf',mode='pro')
        initial=ui('openEditor',mode='pro')
        assert initial['file']==args['file'] and initial['rawText']==ui('load',raw=True,**args)['rawText']
        for scope in ('sys','both','mod'):
            inv=ui('inventory',where=scope,scene='daily',file=args['file'],mode='pro')
            for key,src in [('sys','config'),('mod','module')]:
                assert inv[key]==([] if scope not in (key,'both') else ui('list',source=src,scene='daily',mode='pro'))
            assert inv['loaded']==ui('load',file=args['file'],source='module' if scope=='mod' else 'config',mode='pro',performance=True)
            assert 'loaded' not in ui('inventory',where=scope,scene='daily',mode='pro')
        ui('inventory',fail=True,mode='cool',where='both',scene='daily')
        ui('openEditor',fail=True,mode='cool')
        print('OK: merged inventory, editor read, stale mode')
        original=files(sysdir)
        ui('save',fail=True,rawText='',expectedText='stale',where='sys',**args)
        ui('load',fail=True,file='../x.conf',source='config')
        ui('apply',fail=True,selected='invalid')
        assert original==files(sysdir)
        lockfile=mod/'thermal_lock'
        stage=mod/'.new.test'
        shutil.copytree(fixture,stage)
        missing=mod/'dali/extreme/thermal-normal.conf'
        missing.unlink()
        keep=mod/'dali/cool/thermal-normal.conf'
        previous=keep.read_bytes()
        keep.write_bytes(b'custom')
        assert not ui('status')['ready']
        for _ in range(2):
            assert ui('fillTemplates',stage=stage.name)
            assert keep.read_bytes()==b'custom' and missing.read_bytes()==(fixture/'extreme/thermal-normal.conf').read_bytes()
        assert ui('status')['ready']
        keep.unlink();keep.symlink_to(missing)
        ui('fillTemplates',stage=stage.name,fail=True)
        keep.unlink();keep.write_bytes(previous)
        shutil.rmtree(stage)
        lockfile.unlink(missing_ok=True)
        for file in ('thermal-normal.conf','files.ini',''):
            env['LOCKED_FILE']=file
            count=root/'lsattr-count';count.write_text('')
            assert ui('status')['locked']==bool(file) and count.read_text().splitlines()==['call']
            ui('apply',selected='pro')
            assert (root/'attrs').read_text().splitlines()[-1]==('+i' if file else '-i')
        mock=lsattr.read_text()
        for invalid in ['exit 1','echo "-------------------- $1"','echo "-------------------- $1"; echo "-------------------- $1"','echo invalid']:
            lsattr.write_text('#!/bin/sh\n'+invalid+'\n')
            before_attrs=(root/'attrs').read_bytes()
            ui('apply',selected='cool',fail=True)
            assert (root/'attrs').read_bytes()==before_attrs and original==files(sysdir)
        lockfile.write_text('0');assert not ui('status')['locked']
        lsattr.write_text(mock)
        print('OK: missing templates, preserved edits, lock detection, incomplete lsattr')
        lockfile.write_text('bad')
        ui('status',fail=True)
        ui('apply',fail=True,selected='cool')
        assert original==files(sysdir)
        lockfile.write_text('0')
        attr=root/'chattr'
        normal=attr.read_text()
        attr.write_text('#!/bin/sh\nexit 1\n')
        ui('apply',fail=True,selected='cool')
        assert files(sysdir)==original and ui('status')['mode']=='pro'
        attr.write_text(normal)
        ui('lock',enabled=True)
        assert ui('status')['locked']
        attr.write_text('#!/bin/sh\necho "$1" >> attrs\n[ "$1" = +i ]\n')
        ui('apply',fail=True,selected='cool')
        assert files(sysdir)==original and (root/'attrs').read_text().splitlines()[-2:]==['-i','+i']
        attr.write_text(normal)
        print('OK: malformed lock setting, unlock failure, lock restoration')
        old_only=sysdir/'thermal-regression-old.conf'
        new_only=mod/'dali/cool/thermal-regression-new.conf'
        old_only.write_bytes(b'old');old_only.chmod(0o640)
        new_only.write_bytes(b'new')
        def snapshot():
            return {p.name:(p.read_bytes(),p.stat().st_ino,p.stat().st_mode,p.stat().st_nlink)
                    for p in sysdir.iterdir()}
        (sysdir/'.foreign').write_bytes(b'preserved on refusal')
        before=snapshot()
        pid=(root/'pid').read_text()
        attrs_before=(root/'attrs').read_bytes()
        error=ui('apply',fail=True,selected='cool')
        assert '未管理项目' in error and snapshot()==before
        assert (root/'pid').read_text()==pid
        assert (root/'attrs').read_text().splitlines()[-2:]==['-i','+i']
        (sysdir/'.foreign').unlink()
        before=snapshot()
        for cmd in ('chown','restorecon'):
            stub=root/cmd
            saved=stub.read_text()
            stub.write_text('#!/bin/sh\nif [ -f fail-once ]; then rm fail-once; exit 1; fi\n')
            (root/'fail-once').touch()
            error=ui('apply',fail=True,selected='cool')
            stub.write_text(saved)
            assert cmd in error and '已回滚' in error and not (root/'fail-once').exists(),error
            assert snapshot()==before and (root/'pid').read_text()==pid
            assert (root/'attrs').read_text().splitlines()[-2:]==['-i','+i']
            assert ui('status')['mode']=='pro' and ui('status')['locked']
        old_only.unlink();new_only.unlink()
        (sysdir/'thermal.current.ini').write_text('keep-on-boot')
        (sysdir/'thermal-normal.conf').unlink()
        subprocess.run([binary,'boot'],cwd=root,env=env,check=True,timeout=12)
        assert (sysdir/'thermal.current.ini').read_text()=='keep-on-boot' and files(sysdir)==original
        print('OK: switch refusal, managed rollback restores extras, boot preserves extras')
        print('OK: chown/restorecon failure rolls back originals, mode marker and lock')
        freq=dict(mode='pro',file=args['file'],scene='daily',where='both',conf={'cpu0':[dict(trig='40000',clr='37000',target='1200000')]})
        r=ui('frequency',**freq)
        assert r['sys']==r['mod']==1 and r['hit']==2,r
        pid=(root/'pid').read_text()
        r=ui('frequency',**freq)
        assert r['sys']==r['mod']==0 and (root/'pid').read_text()==pid
        assert (root/'attrs').read_text().splitlines()[-1]=='+i'
        ui('lock',enabled=False)
        assert not ui('status')['locked']
        for op,src,target in [('dec',fixture/'pro',root/'plain'),('enc',fixture/'pro',root/'copy')]:
            assert ui('batch',op=op,src='ext',extDir=str(src),out=str(target))['ok']
        assert files(root/'copy')==files(fixture/'pro')
        ui('batch',fail=True,op='dec',src='ext',extDir=str(root/'copy'),out=str(root/'copy'))
        assert ui('status')['mode']=='pro'
        print('OK: unrelated files, stale source, invalid inputs, dual writes, idempotence, relock, batch')

        factory=sysdir.parent/'factory'
        factory.mkdir()
        ui('apply',selected='factory',fail=True)
        assert ui('status')['mode']=='pro'
        (factory/'thermal-normal.conf').write_bytes(b'')
        ui('apply',selected='factory',fail=True)
        assert ui('status')['mode']=='pro'
        (factory/'thermal-normal.conf').write_bytes(b'opaque-original')
        (factory/'thermal-chg-only.conf').write_bytes(b'other-original')
        (factory/'unrelated.conf').write_bytes(b'skip')
        ui('lock',enabled=True)
        result=ui('apply',selected='factory',withStatus=True)
        assert result['mode']=='factory' and result['locked'] and not result['edited'] and result['needsRestore']
        assert files(sysdir)==files(factory) and not (sysdir/'unrelated.conf').exists()
        (sysdir/'thermal-normal.conf').write_bytes(b'edited')
        assert ui('status')['edited'] and (factory/'thermal-normal.conf').read_bytes()==b'opaque-original'
        ui('apply',selected='official',withStatus=True)
        assert not list(sysdir.iterdir()) and not ui('status')['locked']
        print('OK: factory missing/empty stops early, exact original copies, edited state and restore')
        shutil.copy(fixture/'pro'/'thermal-normal.conf',factory/'thermal-normal.conf')
        original=(source/chg).read_bytes()
        (factory/chg).write_bytes(original)
        gaps=ui('status')['missingTemplates']
        assert set(gaps)=={f'{m}/{chg}' for m in ('cool','pro','extreme','danger')}
        shutil.copytree(generated,stage)
        ui('fillTemplates',stage=stage.name)
        assert not ui('status')['missingTemplates']
        (mod/'dali'/'danger'/chg).write_bytes(b'')
        assert not ui('status')['missingTemplates']
        (mod/'dali'/'pro'/chg).unlink()
        assert ui('status')['missingTemplates']==['pro/'+chg]
        (factory/'thermal-other.conf').write_bytes(original)
        assert len(ui('status')['missingTemplates'])==5
        (factory/'thermal-other.conf').unlink()
        print('OK: missing files across modes, placeholder, new factory file, repair')
        ui('apply',selected='factory')
        params=dict(source='config',file=chg,mode='factory')
        assert not ui('load',**params)['placeholder']
        text=ui('load',raw=True,**params)['rawText']
        assert text.encode()==original
        normal_path=sysdir/'thermal-normal.conf'
        normal_bytes=normal_path.read_bytes()
        normal_path.write_bytes(b'bad')
        ui('save',fail=True,where='sys',rawText=text,expectedText=text,**params)
        assert (sysdir/chg).read_bytes()==original
        normal_path.write_bytes(normal_bytes)
        for _ in range(2):
            changed=text+'polling\t2000\n'
            ui('save',where='sys',rawText=changed,expectedText=text,**params)
            assert ui('load',raw=True,**params)['rawText']==changed
            assert (sysdir/chg).read_bytes()!=changed.encode()
            text=changed
        assert (factory/chg).read_bytes()==original and ui('status')['edited']
        print('OK: optional chg-only, plaintext load, key failure, encrypted resave')
        # Editor save restarts mi_thermald only when system config content changes.
        ui('apply',selected='pro',withStatus=True)
        base_txt=ui('load',source='config',file='thermal-normal.conf',raw=True,mode='pro')['rawText']
        pid=(root/'pid').read_text()
        r=ui('save',source='config',where='sys',file='thermal-normal.conf',rawText=base_txt,expectedText=base_txt,mode='pro')
        assert r['sys']==0 and (root/'pid').read_text()==pid, r
        changed_txt=base_txt+'# save-restart-check\n'
        r=ui('save',source='config',where='sys',file='thermal-normal.conf',rawText=changed_txt,expectedText=base_txt,mode='pro')
        assert r['sys']==1 and (root/'pid').read_text()!=pid, r
        ui('apply',selected='official',withStatus=True)
        print('OK: editor save restarts service on change and skips restart when unchanged')


if __name__ == '__main__':
    binary = find_binary()
    if len(sys.argv) > 1:
        run_tests(Path(sys.argv[1]).resolve(), binary)
    else:
        with tempfile.TemporaryDirectory() as fixture_tmp:
            fixture = Path(fixture_tmp) / 'fixture'
            build_fixture_main([str(fixture), '--binary', str(binary)])
            run_tests(fixture, binary)
