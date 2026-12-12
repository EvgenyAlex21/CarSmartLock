package com.novadrive.ui

import android.annotation.SuppressLint
import android.graphics.Color as AndroidColor
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.viewinterop.AndroidView
import org.json.JSONArray
import org.json.JSONObject

/**
 * Lightweight OpenStreetMap slippy map. It draws raster OSM tiles directly and
 * deliberately does not depend on Leaflet/unpkg/CDN JavaScript. That keeps the
 * map usable in WebView environments where third-party scripts are blocked.
 */
data class OsmMapPoint(val latitude: Double, val longitude: Double)

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun OsmTileMapView(
    points: List<OsmMapPoint>,
    selectedIndex: Int = 0,
    modifier: Modifier = Modifier
) {
    val validPoints = remember(points) {
        points.filter { it.latitude.isFinite() && it.longitude.isFinite() &&
            it.latitude in -90.0..90.0 && it.longitude in -180.0..180.0 }
    }
    val routeJson = remember(validPoints) {
        JSONArray().apply {
            validPoints.forEach { point -> put(JSONArray().put(point.latitude).put(point.longitude)) }
        }.toString()
    }
    val html = remember(routeJson) { buildOsmTileMapHtml(routeJson) }
    val safeIndex = selectedIndex.coerceIn(0, (validPoints.size - 1).coerceAtLeast(0))
    val currentSelectedIndex by rememberUpdatedState(safeIndex)
    var webView by remember(routeJson) { mutableStateOf<WebView?>(null) }
    var pageReady by remember(routeJson) { mutableStateOf(false) }

    Box(modifier = modifier.background(Color(0xFFE8EDF1)), contentAlignment = Alignment.Center) {
        if (validPoints.isEmpty()) {
            Text("Координаты маршрута недоступны", color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { context ->
                    WebView(context).apply {
                        setBackgroundColor(AndroidColor.rgb(232, 237, 241))
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = false
                        settings.allowFileAccess = false
                        settings.allowContentAccess = false
                        settings.javaScriptCanOpenWindowsAutomatically = false
                        settings.setSupportMultipleWindows(false)
                        settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW
                        settings.cacheMode = android.webkit.WebSettings.LOAD_DEFAULT
                        settings.userAgentString = "${settings.userAgentString} NovaDrive/0.9.7 (Android; OpenStreetMap raster tiles)"
                        webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean =
                                request?.isForMainFrame == true

                            override fun onPageFinished(view: WebView?, url: String?) {
                                pageReady = true
                                view?.evaluateJavascript("window.novaSetSelected(${currentSelectedIndex});", null)
                            }
                        }
                        webView = this
                        loadDataWithBaseURL("https://www.openstreetmap.org/", html, "text/html", "UTF-8", null)
                    }
                },
                update = { view ->
                    webView = view
                    if (pageReady) view.evaluateJavascript("if (window.novaSetSelected) window.novaSetSelected(${currentSelectedIndex});", null)
                },
                onRelease = { view ->
                    view.stopLoading()
                    view.settings.javaScriptEnabled = false
                    view.removeAllViews()
                    view.destroy()
                    if (webView === view) webView = null
                    pageReady = false
                }
            )
            LaunchedEffect(currentSelectedIndex, routeJson, pageReady) {
                if (pageReady) webView?.evaluateJavascript("if (window.novaSetSelected) window.novaSetSelected(${currentSelectedIndex});", null)
            }
        }
    }
}

private fun buildOsmTileMapHtml(routeJson: String): String = """
<!doctype html>
<html><head><meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no">
<style>
html,body,#map{height:100%;width:100%;margin:0;padding:0;overflow:hidden;background:#e8edf1;font-family:Arial,sans-serif}
#map{position:relative;touch-action:none;user-select:none;-webkit-user-select:none}
#tiles,#overlay{position:absolute;inset:0;width:100%;height:100%}
.tile{position:absolute;width:256px;height:256px;border:0;max-width:none}
#overlay{pointer-events:none;overflow:visible}
#controls{position:absolute;top:10px;right:10px;display:flex;flex-direction:column;gap:5px;z-index:5}
#controls button{width:37px;height:37px;border:0;border-radius:8px;background:#fff;color:#17212b;font-size:23px;box-shadow:0 1px 5px #0005}
#attrib{position:absolute;right:4px;bottom:2px;z-index:5;background:#ffffffd9;color:#333;font-size:10px;padding:2px 4px;border-radius:3px}
#status{position:absolute;left:8px;right:55px;top:8px;z-index:6;background:#fffffff0;color:#26323c;padding:8px 10px;border-radius:7px;font-size:11px;display:none}
#retry{margin-left:7px;border:0;background:#d9e7e4;color:#103d37;border-radius:4px;padding:4px 7px}
</style></head><body><div id="map"><div id="tiles"></div><svg id="overlay"></svg><div id="controls"><button id="plus" aria-label="Увеличить">+</button><button id="minus" aria-label="Уменьшить">−</button><button id="recenter" aria-label="К маршруту">⌖</button></div><div id="status"></div><div id="attrib">© OpenStreetMap contributors</div></div>
<script>
(function(){
 const coords = $routeJson;
 const map = document.getElementById('map');
 const tiles = document.getElementById('tiles');
 const svg = document.getElementById('overlay');
 const status = document.getElementById('status');
 const NS = 'http://www.w3.org/2000/svg';
 let zoom = 16, centerX = 0, centerY = 0, originX = 0, originY = 0;
 let width = 0, height = 0, failed = 0, loaded = 0, drag = null;
 const tileSize = 256;
 function clamp(v,a,b){return Math.max(a,Math.min(b,v));}
 function project(lat,lon,z){
   const n = Math.pow(2,z), s = tileSize*n;
   const latRad = clamp(lat,-85.05112878,85.05112878)*Math.PI/180;
   return {x:(lon+180)/360*s,y:(1-Math.asinh(Math.tan(latRad))/Math.PI)/2*s};
 }
 function unproject(x,y,z){
   const s=tileSize*Math.pow(2,z), lon=x/s*360-180;
   const n=Math.PI-2*Math.PI*y/s, lat=180/Math.PI*Math.atan(Math.sinh(n));
   return {lat:lat,lon:lon};
 }
 function fitRoute(){
   const p=coords.map(c=>project(c[0],c[1],18));
   if(!p.length){return;}
   for(let z=18;z>=3;z--){
     const q=coords.map(c=>project(c[0],c[1],z));
     const xs=q.map(v=>v.x), ys=q.map(v=>v.y);
     const pad=64;
     if(Math.max(...xs)-Math.min(...xs)<=Math.max(1,width-pad*2) && Math.max(...ys)-Math.min(...ys)<=Math.max(1,height-pad*2)){zoom=z;break;}
   }
   const q=coords.map(c=>project(c[0],c[1],zoom));
   const xs=q.map(v=>v.x), ys=q.map(v=>v.y);
   centerX=(Math.min(...xs)+Math.max(...xs))/2;
   centerY=(Math.min(...ys)+Math.max(...ys))/2;
   if(q.length===1){zoom=16;const one=project(coords[0][0],coords[0][1],zoom);centerX=one.x;centerY=one.y;}
 }
 function svgEl(tag,attrs){const el=document.createElementNS(NS,tag);Object.keys(attrs||{}).forEach(k=>el.setAttribute(k,attrs[k]));return el;}
 function drawOverlay(){
   svg.setAttribute('viewBox','0 0 '+width+' '+height);svg.innerHTML='';
   if(!coords.length)return;
   const pts=coords.map(c=>{const p=project(c[0],c[1],zoom);return [p.x-originX,p.y-originY];});
   if(pts.length>1){
     const path=svgEl('polyline',{points:pts.map(p=>p.join(',')).join(' '),fill:'none',stroke:'#078b79','stroke-width':'5','stroke-linecap':'round','stroke-linejoin':'round','opacity':'0.93'});svg.appendChild(path);
   }
   function dot(p,fill,r){svg.appendChild(svgEl('circle',{cx:p[0],cy:p[1],r:r,fill:fill,stroke:'#fff','stroke-width':'3'}));}
   if(pts.length>1){dot(pts[0],'#15965e',7);dot(pts[pts.length-1],'#e65b65',7);}
   const i=clamp(Number(window.novaSelectedIndex||0),0,pts.length-1);
   dot(pts[i],'#f0a52e',8);
 }
 function drawTiles(){
   width=map.clientWidth;height=map.clientHeight;if(!width||!height)return;
   originX=centerX-width/2;originY=centerY-height/2;
   tiles.innerHTML='';failed=0;loaded=0;status.style.display='none';
   const minX=Math.floor(originX/tileSize),maxX=Math.floor((originX+width)/tileSize);
   const minY=Math.floor(originY/tileSize),maxY=Math.floor((originY+height)/tileSize);
   const world=Math.pow(2,zoom);
   for(let ty=minY;ty<=maxY;ty++){
     if(ty<0||ty>=world)continue;
     for(let tx=minX;tx<=maxX;tx++){
       const wrapped=((tx%world)+world)%world;
       const img=document.createElement('img');img.className='tile';img.alt='';img.draggable=false;
       img.style.left=(tx*tileSize-originX)+'px';img.style.top=(ty*tileSize-originY)+'px';
       img.onload=()=>{loaded++;if(loaded>0)status.style.display='none';};
       img.onerror=()=>{failed++;if(failed>=Math.min(8,(maxX-minX+1)*(maxY-minY+1))&&loaded===0){status.innerHTML='Не загружаются тайлы OpenStreetMap. Проверь интернет-доступ к tile.openstreetmap.org. <button id="retry">Повторить</button>';status.style.display='block';const b=document.getElementById('retry');if(b)b.onclick=drawTiles;}};
       img.src='https://tile.openstreetmap.org/'+zoom+'/'+wrapped+'/'+ty+'.png';tiles.appendChild(img);
     }
   }
   drawOverlay();
 }
 function resize(){const oldW=width,oldH=height;if(!oldW||!oldH){width=map.clientWidth;height=map.clientHeight;fitRoute();}else if(oldW!==map.clientWidth||oldH!==map.clientHeight){width=map.clientWidth;height=map.clientHeight;}drawTiles();}
 window.novaSelectedIndex=0;
 window.novaSetSelected=function(index){window.novaSelectedIndex=clamp(Number(index)||0,0,Math.max(0,coords.length-1));drawOverlay();};
 document.getElementById('plus').onclick=()=>{if(zoom<19){const c=unproject(centerX,centerY,zoom);zoom++;const p=project(c.lat,c.lon,zoom);centerX=p.x;centerY=p.y;drawTiles();}};
 document.getElementById('minus').onclick=()=>{if(zoom>3){const c=unproject(centerX,centerY,zoom);zoom--;const p=project(c.lat,c.lon,zoom);centerX=p.x;centerY=p.y;drawTiles();}};
 document.getElementById('recenter').onclick=()=>{fitRoute();drawTiles();};
 map.addEventListener('pointerdown',e=>{if(e.target.closest('#controls')||e.target.closest('#status'))return;drag={x:e.clientX,y:e.clientY};map.setPointerCapture(e.pointerId);});
 map.addEventListener('pointermove',e=>{if(!drag)return;const dx=e.clientX-drag.x,dy=e.clientY-drag.y;tiles.style.transform='translate('+dx+'px,'+dy+'px)';svg.style.transform='translate('+dx+'px,'+dy+'px)';});
 map.addEventListener('pointerup',e=>{if(!drag)return;const dx=e.clientX-drag.x,dy=e.clientY-drag.y;centerX-=dx;centerY-=dy;drag=null;tiles.style.transform='';svg.style.transform='';drawTiles();});
 map.addEventListener('pointercancel',()=>{drag=null;tiles.style.transform='';svg.style.transform='';drawTiles();});
 width=map.clientWidth;height=map.clientHeight;fitRoute();drawTiles();
 if(window.ResizeObserver){new ResizeObserver(resize).observe(map);}else{window.addEventListener('resize',resize);}
})();
</script></body></html>
""".trimIndent()
