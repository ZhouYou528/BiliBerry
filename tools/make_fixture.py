"""Build two programmatic test resources. No external media or recordings."""
from pathlib import Path
from PIL import Image, ImageFont, ImageDraw
from subprocess import Popen,PIPE
import sys
ROOT=Path(__file__).resolve().parent.parent
assets=ROOT/'assets'
bg='#321826';white='#FFFFFF';accent='#FB7299';pink='#FFBECE'
def logo():
    icon=Image.new('RGBA',(368,368),(0,0,0,0));d=ImageDraw.Draw(icon)
    d.rounded_rectangle((16,22,351,357),radius=78,fill='#B43561')
    d.rounded_rectangle((16,12,351,347),radius=78,fill=accent)
    d.rounded_rectangle((20,16,347,343),radius=75,outline='#FF99B7',width=6)
    for x,x2 in [(115,160),(253,208)]:
        d.line((x,67,x2,111),fill=white,width=19)
        d.ellipse((x-9,58,x+9,76),fill=white)
    for x in (110,258): d.rounded_rectangle((x-13,257,x+13,289),radius=9,fill=white)
    d.rounded_rectangle((55,99,313,277),radius=42,fill=white)
    d.rounded_rectangle((78,122,290,254),radius=23,fill='#F25184')
    d.rounded_rectangle((81,130,287,254),radius=22,fill=accent)
    d.polygon([(159,142),(159,234),(235,188)],fill=white)
    icon.resize((92,92),Image.Resampling.LANCZOS).quantize(colors=64).save(assets/'icon.png',optimize=True)
def font(n,bold=False):
    return ImageFont.truetype('/System/Library/Fonts/Supplemental/Arial'+(' Bold' if bold else '')+'.ttf',n)
def frame(n):
    frame=Image.new('RGB',(640,360),bg)
    d=ImageDraw.Draw(frame)
    d.polygon(((32,28),(32,54),(53,41)),accent)
    d.text((65,25),'BiliBerry',font=font(26,True),fill=white)
    d.text((608,32),'640 x 360   /   H.264',anchor='rt',font=font(18,True),fill=accent)
    for i,color in enumerate([accent,'#FA90AE','#FF9BBA',pink,'#FFD3DF','#FFF5F8']):
        d.rectangle((32+96*i,75,125+96*i,86),fill=color)
    d.text((29,119),'00:%02d'%(n//20),font=font(102,True),fill=white)
    d.text((34,249),'10 SEC     /     SILENT',font=font(18,True),fill='#FFD4E3')
    for i in range(10):
        x=388+i%5*46;y=135+i//5*52
        d.rounded_rectangle((x,y,x+34,y+36),radius=6,fill=pink if i==n//20 else (accent if i<n//20 else '#66384F'))
    d.rounded_rectangle((32,308,607,319),radius=5,fill='#66384F')
    d.rectangle((32,308,32+575*n//199,319),fill=accent)
    return frame
if __name__=='__main__':
    logo()
    # The AAC track is digital silence, solely to exercise demuxing alongside AVC.
    proc=Popen([sys.argv[1],'-loglevel','error','-y','-f','rawvideo','-pix_fmt','rgb24','-s','640x360','-r','20','-i','pipe:0',
        '-f','lavfi','-i','anullsrc=r=44100:cl=mono','-t','10','-pix_fmt','yuv420p','-c:v','libx264','-profile:v','baseline',
        '-level:v','3.0','-g','200','-preset','slow','-crf','29','-threads','1','-c:a','aac','-profile:a','aac_low','-b:a','48k',
        '-movflags','+faststart',str(assets/'probe.mp4')],stdin=PIPE)
    for i in range(200):proc.stdin.write(frame(i).tobytes())
    proc.stdin.close()
    if proc.wait():raise SystemExit('Encoding failed')
