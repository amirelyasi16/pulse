import json, pathlib, re, shutil
cfg = json.load(open('capacitor.config.json', encoding='utf-8'))
ver = json.load(open('version.json'))
pkg = cfg['appId']
A = pathlib.Path('android/app')

# 1) native Java files into the app package
dst = A / 'src/main/java' / pkg.replace('.', '/')
dst.mkdir(parents=True, exist_ok=True)
for f in pathlib.Path('native').glob('*.java'):
    t = f.read_text(encoding='utf-8').replace('package com.pulse.player;', f'package {pkg};')
    (dst / f.name).write_text(t, encoding='utf-8')

# 2) manifest: permissions + media service
m = A / 'src/main/AndroidManifest.xml'
x = m.read_text(encoding='utf-8')
perms = '''<uses-permission android:name="android.permission.READ_MEDIA_AUDIO"/>
    <uses-permission android:name="android.permission.READ_EXTERNAL_STORAGE" android:maxSdkVersion="32"/>
    <uses-permission android:name="android.permission.POST_NOTIFICATIONS"/>
    <uses-permission android:name="android.permission.FOREGROUND_SERVICE"/>
    <uses-permission android:name="android.permission.FOREGROUND_SERVICE_MEDIA_PLAYBACK"/>
    <uses-permission android:name="android.permission.WAKE_LOCK"/>
    '''
svc = '<service android:name=".PulseService" android:exported="false" android:foregroundServiceType="mediaPlayback"/>\n    '
x = x.replace('<application', perms + '<application', 1).replace('</application>', svc + '</application>', 1)
m.write_text(x, encoding='utf-8')

# 3) gradle: media dependency + version
g = A / 'build.gradle'
t = g.read_text()
t = re.sub(r'versionCode\s+\d+', f'versionCode {ver["code"]}', t)
t = re.sub(r'versionName\s+"[^"]*"', f'versionName "{ver["name"]}"', t)
g.write_text(t + "\ndependencies {\n    implementation 'androidx.media:media:1.7.0'\n}\n")

# 4) launcher icons
shutil.copytree('icons/res', A / 'src/main/res', dirs_exist_ok=True)
print('patched', pkg, ver)
