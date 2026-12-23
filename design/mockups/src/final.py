"""Approved design: A, with D's 'g' mark in A's style and B's floating dock. Reuses a.py's screens."""
import re
import a
from common import *
INK,LIL,PNK,GRN,CRM='#1A1718','#DAC9FB','#F9E4F7','#CBEAB6','#FFFCF7'
G=f'<rect x="0" y="46" width="74" height="21" fill="{GRN}"/><path d="M80 0V100" stroke="{INK}" stroke-width="1.8"/><text x="46" y="67" text-anchor="middle" font-family="Libre Caslon Display" font-size="74" fill="{INK}">g</text>'
L=f'<svg viewBox="0 0 100 100"><rect width="100" height="100" fill="{LIL}"/>{G}</svg>'
small=f'<svg width="42" height="42" viewBox="0 0 100 100" style="border-radius:12px"><rect width="100" height="100" fill="{LIL}"/>{G}</svg>'
def dock(i):
    s=''
    for k,x in enumerate(['book','cards','quiz','chart']):
        s+=f'<span style="color:{INK if k==i else "#857E86"}">{ic(x,27,w=2.2 if k==i else 1.6)}</span>'
        if k==1: s+=f'<b>{ic("mic",30,"#fff",1.8)}</b>'
    return f'<div class="dock">{s}</div>'
def fix(h,i=None):
    h=h.replace(a.st,small)
    if i is not None: h=h[:h.index('<div class="nav">')]+dock(i)
    return h
lib=fix(a.lib,0).replace('</div><div class="dock">',f'</div><div class="li"><div class="sbw"><h4>susurrus</h4><span class="s">Dracula</span></div><p>a whispering or rustling sound</p></div><div class="dock">')
css=a.css+f'''.dock{{position:absolute;left:34px;right:34px;bottom:24px;height:74px;background:#fff;border:1.5px solid {INK};border-radius:40px;display:flex;align-items:center;justify-content:space-around;padding:0 8px;z-index:3}}.dock b{{width:72px;height:72px;border-radius:50%;background:{INK};display:flex;align-items:center;justify-content:center;margin-top:-28px;box-shadow:0 0 0 5px {CRM}}}'''
cells=[phone('Library',lib),phone('Word card',a.card),phone('Add by voice',f'<div style="position:absolute;inset:0;background:{GRN};z-index:-1"></div>'+a.voice,'z'),phone('Flashcard, answer side',fix(a.flash)),phone('Quiz',fix(a.quiz)),phone('Tracker',fix(a.track,3)),home(a.wd.replace(a.st,small.replace('<rect width="100" height="100" fill="#DAC9FB"/>','')),L)]
open('final.html','w',encoding='utf8').write(page('Gloss, approved design','Pastel Editorial, with the margin “g” mark and the floating dock','family=Libre+Caslon+Display&family=Figtree:wght@400;600;700',css,cells,[('Cream',CRM),('Ink',INK),('Lilac',LIL),('Pink',PNK),('Green',GRN)],L,'<p>The mark is a highlighted “g” beside a margin line.<br><br>Libre Caslon Display, Figtree</p>','#E9E5DE',INK))
