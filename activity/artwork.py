"""Imágenes del proveedor real, normalizadas y limitadas. Sin imágenes de demostración."""
import colorsys
import hashlib
import io
import urllib.request
from PIL import Image,ImageOps

Image.MAX_IMAGE_PIXELS=16_000_000

def normalize(raw):
    if len(raw)>4_000_000:raise ValueError('Portada demasiado grande')
    with Image.open(io.BytesIO(raw)) as original:
        image=ImageOps.exif_transpose(original).convert('RGB');image.thumbnail((512,512))
        small=image.resize((48,48)).quantize(colors=8).convert('RGB')
        colors=small.getcolors(2304) or []
        def score(item):
            count,color=item;h,s,v=colorsys.rgb_to_hsv(*(c/255 for c in color))
            return count*(.25+s)*(1 if .12<v<.95 else .15)
        palette=[list(color) for _,color in sorted(colors,key=score,reverse=True)[:5]]
        # Fondo claro derivado de la imagen, con tinta original siempre legible.
        base=palette[0] if palette else [153,214,170]
        background=[int(c*.35+255*.65) for c in base]
        out=io.BytesIO();image.save(out,format='JPEG',quality=86,optimize=True);data=out.getvalue()
        return {'id':hashlib.sha256(data).hexdigest(),'palette':palette,'background':background,'bytes':data}

def download(url,allowed_hosts):
    from urllib.parse import urlparse
    parsed=urlparse(url)
    if parsed.scheme!='https' or parsed.hostname not in allowed_hosts or parsed.username or parsed.port not in (None,443):raise ValueError('Origen de imagen no permitido')
    class NoRedirect(urllib.request.HTTPRedirectHandler):
        def redirect_request(self,*args):return None
    opener=urllib.request.build_opener(urllib.request.ProxyHandler({}),NoRedirect())
    req=urllib.request.Request(url,headers={'User-Agent':'BMO-local/1.0'})
    with opener.open(req,timeout=5) as response:
        if not response.headers.get_content_type().startswith('image/'):raise ValueError('No es una imagen')
        return normalize(response.read(4_000_001))
