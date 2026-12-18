from pathlib import Path
import hashlib,json,re,subprocess,zipfile
apk=Path('app/build/outputs/apk/release/PhotoMark-v1.0.apk')
sdk=Path('/opt/android-sdk-linux/build-tools/34.0.0')
with zipfile.ZipFile(apk) as z:
    names=z.namelist()
    assert 'AndroidManifest.xml' in names
    dex=[n for n in names if re.fullmatch(r'classes\d*\.dex',n)]
    assert dex
    data=b''.join(z.read(n) for n in dex)
    forbidden=[b'admob',b'gms/ads',b'gms.ads',b'facebook/ads',b'applovin',b'unity3d/ads',b'Lcom/google/android/gms/',b'Lcom/google/firebase/']
    assert not any(s in data.lower() for s in forbidden),'Ad package found'
    assert b'Landroidx/core/content/FileProvider;' in data
manifest=subprocess.check_output([str(sdk/'aapt2'),'dump','xmltree',str(apk),'--file','AndroidManifest.xml'],text=True)
Path('evidence/manifest.txt').write_text(manifest)
assert 'android.intent.action.SEND' in manifest
assert 'android.intent.action.EDIT' in manifest
assert 'androidx.core.content.FileProvider' in manifest
assert 'android.permission.INTERNET' not in manifest
assert 'android.permission.CAMERA' not in manifest
assert 'image/*' in manifest
for bad in ['rickapi','rickh','rickv','photomark-app','192.168.','10.0.']:
    assert bad not in manifest,bad
badging=subprocess.check_output([str(sdk/'aapt2'),'dump','badging',str(apk)],text=True)
assert 'application-debuggable' not in badging
Path('evidence/badging.txt').write_text(badging)
signature=subprocess.check_output([str(sdk/'apksigner'),'verify','--verbose','--print-certs',str(apk)],text=True)
Path('evidence/signature.txt').write_text(signature)
result={'apk':str(apk),'bytes':apk.stat().st_size,'sha256':hashlib.sha256(apk.read_bytes()).hexdigest(),'dex_files':dex,'ACTION_SEND':True,'ACTION_EDIT':True,'FileProvider':True,'INTERNET':False,'ad_package_signatures':False,'signed_release':True,'debuggable':False,'google_play_services_packages':False}
Path('evidence/apk-verification.json').write_text(json.dumps(result,indent=2)+'\n')
print(json.dumps(result,indent=2))
