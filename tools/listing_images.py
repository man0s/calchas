"""Builds the images of the store listing, the site and the social preview from the app's screenshots.

Run from the repository root after `./gradlew recordRoborazziPlayDebug`. Needs Pillow and Chrome;
set CHROME to its path if it is not in the default macOS location.
"""
import glob
import os
import subprocess
import tempfile
from PIL import Image

CHROME = os.environ.get('CHROME', '/Applications/Google Chrome.app/Contents/MacOS/Google Chrome')
root=os.getcwd();sh=f'file://{root}/app/src/test/screenshots/';W=tempfile.mkdtemp()
def shot(html,w,h,out):
    open(W+'/p.html','w').write(html)
    subprocess.run([CHROME,'--headless=new','--disable-gpu','--hide-scrollbars','--allow-file-access-from-files',f'--window-size={w},{h}','--force-device-scale-factor=1',f'--screenshot={W}/o.png',f'file://{W}/p.html'],stderr=subprocess.DEVNULL,check=True)
    i=Image.open(W+'/o.png').convert('RGB'); assert i.size==(w,h),i.size; i.save(out,optimize=True)
css='''*{margin:0;box-sizing:border-box}body{font-family:-apple-system,"SF Pro Display",Helvetica,Arial,sans-serif;overflow:hidden;position:relative;color:#f2f2ff;background:radial-gradient(circle at 85% 5%,#6c5cff66,transparent 55%),radial-gradient(circle at 0% 100%,#ff6fb23d,transparent 50%),#0d0e1f}
body.l{color:#17183a;background:radial-gradient(circle at 85% 5%,#6c5cff40,transparent 55%),radial-gradient(circle at 0% 100%,#ff6fb233,transparent 50%),#fbfaff}
.ph{position:absolute;background:linear-gradient(160deg,#3a3c66,#121326);box-shadow:0 40px 90px #0008}.ph img{display:block;width:100%}'''
def phone(src,x,y,w,rot=0,z=1): p=w*.028;return f'<div class="ph" style="left:{x}px;top:{y}px;width:{w}px;padding:{p}px;border-radius:{w*.14}px;transform:rotate({rot}deg);z-index:{z}"><img src="{sh}{src}.png" style="border-radius:{w*.115}px"></div>'
T={'en-US':('en_light','l',['The people you need, first','The right app for each person','Every call, one simple screen','Dial without distractions','Your colours, 26 languages'],'Who will you<br>call next?','Learns on your phone.<br>Stays on your phone.'),
   'el-GR':('el_dark','',['Πρώτοι όσοι χρειάζεστε','Ο σωστός τρόπος για τον καθένα','Κάθε κλήση, μία απλή οθόνη','Κλήση χωρίς περισπασμούς','Τα χρώματά σας, 26 γλώσσες'],'Ποιον θα<br>καλέσετε μετά;','Μαθαίνει στο κινητό σας.<br>Μένει στο κινητό σας.')}
for l,(v,cls,caps,head,sub) in T.items():
    out=f'fastlane/metadata/android/{l}/images/'
    for n,(cap,scr) in enumerate(zip(caps,['home','details','incoming_call','keypad',None]),1):
        ph=phone(f'{scr}_{v}',165,330,750) if scr else phone('home_de_amoled_ocean',-70,520,520,-7)+phone('home_ar_rtl_sunset',630,520,520,7)+phone('home_ja_forest_high_contrast',255,400,570,0,2)
        shot(f'<meta charset=utf-8><style>{css}h1{{font-size:76px;line-height:1.08;letter-spacing:-2px;font-weight:800;text-align:center;position:absolute;left:70px;right:70px;top:60px;height:230px;display:grid;place-items:center;text-wrap:balance}}</style><body class="{cls}" style="width:1080px;height:1920px"><h1>{cap}</h1>{ph}</body>',1080,1920,out+f'phoneScreenshots/{n}.png')
    shot(f'<meta charset=utf-8><style>{css}h1{{font-size:62px;line-height:1.05;letter-spacing:-2px;font-weight:850;position:absolute;left:64px;top:128px}}h1 b{{font-weight:850;background:linear-gradient(90deg,#a99cff,#ff9ecf);-webkit-background-clip:text;color:transparent}}p{{position:absolute;left:66px;top:296px;font-size:27px;line-height:1.4;color:#c3c5e6}}</style><body style="width:1024px;height:500px"><h1>{head.split("<br>")[0]}<br><b>{head.split("<br>")[1]}</b></h1><p>{sub}</p>{phone("details_"+v,560,95,225,-7)}{phone("home_"+v,735,50,250,5,2)}</body>',1024,500,out+'featureGraphic.png')
    Image.open('docs/play/icon-512.png').save(out+'icon.png')

# The site uses smaller copies.
for f in glob.glob('docs/assets/img/*_*.png'):
    Image.open('app/src/test/screenshots/'+os.path.basename(f)).convert('RGB').resize((507,1100),Image.LANCZOS).save(f,optimize=True)

out=os.path.abspath('docs/social-preview.png')
subprocess.run([CHROME,'--headless=new','--disable-gpu','--hide-scrollbars','--allow-file-access-from-files','--window-size=1280,640','--force-device-scale-factor=1',f'--screenshot={out}',f'file://{root}/docs/social-preview.html'],stderr=subprocess.DEVNULL,check=True)
Image.open(out).convert('RGB').save(out,optimize=True)
