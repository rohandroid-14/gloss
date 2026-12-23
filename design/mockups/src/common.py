import random
P={'mic':'<rect x="9" y="3" width="6" height="11" rx="3"/><path d="M5 11a7 7 0 0 0 14 0M12 18v3"/>',
'book':'<path d="M4 5c3-1 6-1 8 1 2-2 5-2 8-1v13c-3-1-6-1-8 1-2-2-5-2-8-1zM12 6v13"/>',
'cards':'<rect x="4" y="7" width="12" height="14" rx="2"/><path d="M8 3h10a2 2 0 0 1 2 2v12"/>',
'quiz':'<circle cx="12" cy="12" r="9"/><path d="M9.5 9.5a2.5 2.5 0 1 1 3.5 2.3c-.7.4-1 .9-1 1.7M12 16.6v.2"/>',
'chart':'<path d="M5 20v-7M12 20V4M19 20v-11"/>','arrow':'<path d="M3 12h18M15 6l6 6-6 6"/>','back':'<path d="M21 12H3M9 6l-6 6 6 6"/>',
'sound':'<path d="M4 9v6h4l5 4V5L8 9zM16 9a4 4 0 0 1 0 6M18.5 6.500a8 8 0 0 1 0 11"/>','search':'<circle cx="11" cy="11" r="7"/><path d="M16 16l5 5"/>',
'x':'<path d="M5 5l14 14M19 5L5 19"/>','key':'<rect x="2" y="6" width="20" height="12" rx="2"/><path d="M6 10h.1M10 10h.1M14 10h.1M18 10h.1M8 14h8"/>','fire':'<path d="M12 3c1 4 6 6 6 11a6 6 0 0 1-12 0c0-3 2-4 2-6 2 1 3 2 3 4 1-2 1-5 1-9z"/>','check':'<path d="M4 12l5 6L20 6"/>'}
def ic(n,s=22,c='currentColor',w=1.6):return f'<svg width="{s}" height="{s}" viewBox="0 0 24 24" fill="none" stroke="{c}" stroke-width="{w}" stroke-linecap="round" stroke-linejoin="round" style="flex:none;display:block">{P[n]}</svg>'
WEEK=[1,0,1,2,1,3,1]; DAYS='MTWTFSS'
random.seed(4); HEAT=[[random.choice([0,0,1,1,2,3]) for _ in range(7)] for _ in range(11)]+[WEEK]
W=[('laconic','adjective','using few words','Middlemarch'),('petrichor','noun','the scent of first rain after a dry spell','Podcast'),('halcyon','adjective','calm, peaceful','Article'),('perfidy','noun','a deliberate breach of trust','Dracula'),('ephemeral','adjective','lasting only a short time','Middlemarch'),('susurrus','noun','a whispering or rustling sound','Dracula')]
IPA='/ləˈkɒnɪk/'; DEF='Using as few words as possible to convey much information.'
ETY='From Latin <i>Laconicus</i>, from Greek <i>Lakōnikós</i>, “of Laconia”, the region of Sparta, whose people were known for terse speech.'
NOTE='The uncle, who answers every question with one word.'; EX='His laconic reply ended the meeting.'
def phone(label,body,cls='',dark=False):
    c='#fff' if dark else 'inherit'
    return f'<div class="cell"><div class="phone {cls}"><div class="sb" style="color:{c}"><span>9:41</span><span>5G&nbsp; 82%</span></div>{body}</div><div class="cap">{label}</div></div>'
def home(widget,icon,cls=''):
    apps=''.join(f'<div class="app" style="background:{c}"></div>' for c in('#2b2b2b','#3a3a3a','#222'))
    return phone('Word of the day widget',f'<div class="clock">09:41</div><div class="date">Sun, 27 Dec</div><div class="wd">{widget}</div><div class="apps"><div style="text-align:center"><div class="app">{icon}</div><span>Gloss</span></div>{"".join(f"<div>{a}</div>" for a in apps.split("</div>")[:-1] and [x+"</div>" for x in apps.split("</div>") if x])}</div>','homescr',True)
def page(title,sub,fonts,css,cells,pal,logo,typ,bg,fg):
    sw=''.join(f'<div class="sw"><i style="background:{h}"></i><b>{n}</b><br>{h}</div>' for n,h in pal)
    return f'''<!doctype html><meta charset=utf8><link rel=stylesheet href="https://fonts.googleapis.com/css2?{fonts}&family=Noto+Sans&family=Doto:wght@800&display=block"><style>
*{{box-sizing:border-box;margin:0}}body{{width:1840px;height:2110px;background:{bg};color:{fg};padding:60px}}
.top{{display:flex;justify-content:space-between;align-items:end;height:100px;padding:0 10px 26px}}.top h1{{font-size:46px;font-weight:500;line-height:1}}.top p{{font-size:20px;opacity:.75}}
.grid{{display:grid;grid-template-columns:repeat(4,390px);gap:34px 53px}}.phone{{width:390px;height:868px;border-radius:44px;overflow:hidden;position:relative;display:flex;flex-direction:column;box-shadow:0 0 0 7px #111,0 18px 40px #0004}}
.sb{{position:relative;z-index:2;height:44px;flex:none;padding:16px 28px 0;display:flex;justify-content:space-between;font:600 13px "Noto Sans"}}.cap{{text-align:center;font-size:17px;padding-top:20px;opacity:.8}}
.ipa{{font-family:"Noto Sans"!important}}.row{{display:flex;align-items:center}}.sbw{{display:flex;justify-content:space-between;align-items:center}}.g1{{flex:1}}
.phone.homescr{{background:radial-gradient(#ffffff1c 1.2px,transparent 1.5px) 0 0/13px 13px,#0c0c0c;color:#fff;padding:0 24px}}.homescr .sb{{padding:16px 4px 0}}.clock{{font:800 92px Doto;margin-top:46px;letter-spacing:-4px}}.date{{font:400 17px "Noto Sans";opacity:.75;margin-bottom:44px}}.wd{{height:250px}}.apps{{display:grid;grid-template-columns:repeat(4,1fr);margin-top:auto;padding-bottom:44px;font:400 12px "Noto Sans"}}.apps>div{{display:flex;flex-direction:column;align-items:center;gap:7px}}.app{{width:62px;height:62px;border-radius:50%;overflow:hidden}}.app svg{{width:62px;height:62px}}
.brand{{padding:26px 6px;height:868px;display:flex;flex-direction:column}}.pal{{display:grid;grid-template-columns:repeat(3,1fr);gap:18px;font-size:14px;line-height:1.35;margin-top:auto}}.sw i{{display:block;height:62px;border-radius:12px;margin-bottom:8px;box-shadow:inset 0 0 0 1px #8884}}
{css}</style><body><div class="top"><h1>{title}</h1><p>{sub}</p></div><div class="grid">{"".join(cells)}<div class="brand"><div style="width:210px;height:210px;border-radius:50px;overflow:hidden">{logo.replace("<svg","<svg width=210 height=210",1)}</div><div class="wm">Gloss</div>{typ}<div class="pal">{sw}</div></div></div>'''
