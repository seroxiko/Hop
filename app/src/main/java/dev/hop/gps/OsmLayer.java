package dev.hop.gps;

import android.content.Context;
import android.graphics.*;
import android.net.http.HttpResponseCache;
import android.os.*;
import android.util.LruCache;
import android.view.View;

import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

/** The UI sees complete, georeferenced map images. Only the visible area is requested. */
final class OsmLayer {
    interface Source { Bitmap read(String key) throws IOException; }
    interface Factory { Source create(Context context); }
    static Factory factory=Network::new;
    private static final class Network implements Source {
        private final File cache;
        private final String agent;
        Network(Context context){
            cache=new File(context.getCacheDir(),"osm-http");
            agent="HopGPS/"+BuildConfig.VERSION_NAME+" ("+context.getPackageName()+"; Android)";
        }
        @Override public Bitmap read(String key)throws IOException {
            synchronized(OsmLayer.class){
                if(HttpResponseCache.getInstalled()==null)HttpResponseCache.install(cache,80L*1024*1024);
            }
            HttpURLConnection conn=(HttpURLConnection)new URL("https://tile.openstreetmap.org/"+key+".png").openConnection();
            conn.setRequestProperty("User-Agent",agent);
            conn.setUseCaches(true);
            conn.setConnectTimeout(5000);conn.setReadTimeout(6500);
            try {
                int code=conn.getResponseCode();
                if(code==429 || code==403 || code==503){
                    int wait=conn.getHeaderFieldInt("Retry-After",code==403?3600:90);
                    throw new Backoff(Math.max(60,wait));
                }
                if(code!=200)throw new IOException("HTTP "+code);
                try(InputStream in=new BufferedInputStream(conn.getInputStream())){
                    Bitmap bitmap=decodePng(in);
                    if(bitmap==null || bitmap.getWidth()!=256 || bitmap.getHeight()!=256)
                        throw new IOException("Bad OSM image");
                    return bitmap;
                }
            }finally{conn.disconnect();}
        }
    }
    // Some Android decoders will return a partial bitmap after a broken transfer.
    // Only put a complete PNG in the cache used to assemble the visible map.
    static Bitmap decodePng(InputStream in)throws IOException{
        ByteArrayOutputStream data=new ByteArrayOutputStream(16384);
        byte[] buffer=new byte[8192];
        for(int n;(n=in.read(buffer))!=-1;){
            if(n>1024*1024-data.size())throw new IOException("Oversized OSM tile");
            data.write(buffer,0,n);
        }
        byte[] bytes=data.toByteArray();
        int last=bytes.length-8;
        if(last<24 || bytes[0]!=(byte)137 || bytes[1]!='P'||bytes[2]!='N'||bytes[3]!='G'||
                bytes[last]!='I'||bytes[last+1]!='E'||bytes[last+2]!='N'||bytes[last+3]!='D')
            throw new IOException("Incomplete OSM tile");
        return BitmapFactory.decodeByteArray(bytes,0,bytes.length);
    }
    private static final class Backoff extends IOException {
        final long ms;
        Backoff(int seconds){ms=1000L*seconds;}
    }
    static final class Area {
        final int z,left,top,right,bottom;
        Area(MapCamera c, int z){
            this.z=z;
            int n=1<<z;
            double u=c.width*.5/c.world();
            left=(int)Math.floor((c.x-u)*n);
            right=(int)Math.ceil((c.x+u)*n);
            top=Math.max(0,(int)Math.floor((c.y-c.cy()/c.world())*n));
            bottom=Math.min(n,(int)Math.ceil((c.y+(c.height-c.cy())/c.world())*n));
        }
        boolean contains(Area b){
            return b!=null && z==b.z && left<=b.left && right>=b.right && top<=b.top && bottom>=b.bottom;
        }
        int count(){return (right-left)*(bottom-top);}
        String key(int x,int y){return z+"/"+Math.floorMod(x,1<<z)+"/"+y;}
    }
    static final class Frame {
        final Area area;
        final Bitmap image;
        final MapStyle style;
        Frame(Area a,Bitmap b,MapStyle theme){area=a;image=b;style=theme;}
        MapCamera projection(MapCamera c,boolean preview){
            double n=1<<area.z;
            if(preview)c=c.limitPreview(area.z+.5);
            return c.inside(area.left/n,area.top/n,area.right/n,area.bottom/n);
        }
        void draw(Canvas canvas,MapCamera c,Paint paint,int alpha){
            double unit=c.world()/(1<<area.z);
            double middle=(area.left+area.right)*.5/(1<<area.z);
            double shift=Math.rint(c.x-middle);
            float x=(float)(c.width*.5+(shift-c.x)*c.world()+area.left*unit);
            float y=(float)(c.cy()-c.y*c.world()+area.top*unit);
            float w=(float)(unit*(area.right-area.left)),h=(float)(unit*(area.bottom-area.top));
            if(x>=c.width || y>=c.height || x+w<=0 || y+h<=0)return;
            // A 1:1 raster at rest should not be softened by subpixel interpolation.
            if(Math.abs(unit-256)<.001){x=Math.round(x);y=Math.round(y);}
            paint.setAlpha(alpha);
            canvas.drawBitmap(image,null,new RectF(x,y,x+w,y+h),paint);
        }
    }
    private final Paint imagePaint=new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Handler main=new Handler(Looper.getMainLooper());
    private final View view;
    private final Source source;
    private final LruCache<String,Bitmap> images;
    private final int tileBudget;
    private final ThreadPoolExecutor io=new ThreadPoolExecutor(3,3,0L,TimeUnit.MILLISECONDS,new LinkedBlockingQueue<>());
    private final ConcurrentHashMap<String,TileRequest> pending=new ConcurrentHashMap<>();
    private Future<?> assembly;
    private final ExecutorService assembler=Executors.newSingleThreadExecutor();
    private final AtomicInteger generation=new AtomicInteger();
    private volatile long blockedUntil;
    private Area wanted,coarse;
    private MapStyle style=MapStyle.read(State.prefs);
    void setStyle(MapStyle next){
        if(style==next || closed)return;
        style=next;
        invalidateRequest();
        if(ready()){message=null;errors=0;}
        else if(wanted!=null)submit();
        view.invalidate();
    }
    private Frame current,previous;
    private long changedAt;
    private int errors;
    private volatile boolean closed;
    private boolean logged;
    private String message;
    private final Runnable request=this::submit;
    private final Runnable slow=this::showSlow;
    private String str(int id){return view.getContext().getString(id);}
    private void showSlow(){
        if(!closed&&!ready()&&message==null){message=str(R.string.map_updating);view.invalidate();}
    }
    private final Runnable retry=()->{if(!closed)submit();};

    OsmLayer(View view){
        this.view=view;
        this.message=str(R.string.map_loading_osm);
        Context context=view.getContext().getApplicationContext();
        source=factory.create(context);
        android.app.ActivityManager am=context.getSystemService(android.app.ActivityManager.class);
        long heap=Runtime.getRuntime().maxMemory()/(1024L*1024L);
        boolean low=am!=null && am.isLowRamDevice();
        int mb=low?5:(int)Math.max(6,Math.min(20,heap/10));
        tileBudget=Math.min(48,mb*3);
        images=new LruCache<String,Bitmap>(mb*1024*1024){
            @Override protected int sizeOf(String key,Bitmap image){return image.getAllocationByteCount();}
        };
    }
    String status(){return message;}
    boolean ready(){return current!=null && current.style==style && current.area.contains(wanted);}
    private void invalidateRequest(){
        generation.incrementAndGet();
        main.removeCallbacks(request);main.removeCallbacks(retry);main.removeCallbacks(slow);
        if(assembly!=null){assembly.cancel(true);assembly=null;}
        for(TileRequest queued:pending.values())if(io.remove(queued))queued.cancel(false);
    }
    void retry(){
        if(closed || ready() || SystemClock.uptimeMillis()<blockedUntil)return;
        invalidateRequest();
        errors=0;message=str(R.string.map_loading_osm);submit();view.invalidate();
    }
    void resume(){
        if(errors>0 && (assembly==null || assembly.isDone()) && SystemClock.uptimeMillis()>=blockedUntil)retry();
    }

    // Match the native OSM zoom level to the logical camera, including on high-density phones.
    static int detailZoom(MapCamera c){
        return Math.max(1,Math.min(19,(int)Math.round(c.zoom)));
    }
    MapCamera draw(Canvas canvas,MapCamera c){
        if(closed || c.width<1 || c.height<1)return c;
        int z=detailZoom(c);
        Area next=new Area(c,z);
        // Keep the frame within a bounded texture size on tablets and split screens.
        int maxX=Math.min(14,Math.max(1,canvas.getMaximumBitmapWidth()/256));
        int maxY=Math.min(14,Math.max(1,canvas.getMaximumBitmapHeight()/256));
        while(z>1 && (next.count()>tileBudget || next.right-next.left>maxX || next.bottom-next.top>maxY))
            next=new Area(c,--z);
        if(wanted==null || !wanted.contains(next) || !next.contains(wanted)){
            invalidateRequest();
            wanted=next;coarse=new Area(c,Math.max(1,z-1));
            if(ready()){message=null;errors=0;}
            else {
                if(current!=null)message=null;
                main.postDelayed(request,current==null?0:65);
            }
        }
        return paint(canvas,c);
    }
    private MapCamera paint(Canvas canvas,MapCamera requested){
        canvas.drawColor(style.paper);
        if(current==null)return requested;
        MapCamera c=current.projection(requested, !ready());
        long elapsed=SystemClock.uptimeMillis()-changedAt;
        if(previous!=null && elapsed<165 && previous.projection(c,true)==c){
            previous.draw(canvas,c,imagePaint,255);
            current.draw(canvas,c,imagePaint,(int)Math.max(0,elapsed*255/165));
            view.postInvalidateOnAnimation();
        }else{
            previous=null;
            current.draw(canvas,c,imagePaint,255);
        }
        return c;
    }
    private void submit(){
        if(closed || wanted==null || ready())return;
        // A retry is now in progress. Do not keep a stale, clickable error
        // over the last good frame while the next one is being assembled.
        if(errors>0 && SystemClock.uptimeMillis()>=blockedUntil){
            message=current==null?str(R.string.map_loading_osm):null;
            view.postInvalidateOnAnimation();
        }
        main.removeCallbacks(slow);
        if(current!=null)main.postDelayed(slow,500);
        int epoch=generation.incrementAndGet();
        Area target=wanted,fallback=coarse;
        MapStyle requested=style;
        boolean needsCoverage=current==null||!current.area.contains(target);
        assembly=assembler.submit(()->{
            if(epoch!=generation.get())return;
            Frame result=load(target,epoch,requested);
            if(result==null && needsCoverage && fallback.z<target.z && epoch==generation.get()
                    && SystemClock.uptimeMillis()>=blockedUntil) {
                // Lower resolution of this same visible region only, if detail was unavailable.
                result=load(fallback,epoch,requested);
            }
            Frame complete=result;
            if(epoch!=generation.get())return;
            main.post(()->{
                if(closed || epoch!=generation.get())return;
                main.removeCallbacks(slow);
                if(complete!=null){
                    previous=current;current=complete;changedAt=SystemClock.uptimeMillis();
                }
                if(ready()){
                    if(BuildConfig.DEBUG && !logged){android.util.Log.d("HopMap","OSM frame ready");logged=true;}
                    errors=0;message=null;
                }
                else{
                    message=current==null?str(R.string.map_unavailable_retry):str(R.string.map_update_retry);
                    long delay=Math.max(blockedUntil-SystemClock.uptimeMillis(),2000L<<Math.min(errors++,5));
                    main.postDelayed(retry,delay);
                }
                view.postInvalidateOnAnimation();
            });
        });
    }
    // A pan can keep most of the same visible tiles. Reuse an in-flight download
    // instead of waiting for an obsolete scene or requesting the same tile again.
    private final class TileRequest extends FutureTask<Bitmap>{
        final String key;
        TileRequest(String key){
            super(()->readTile(key));
            this.key=key;
        }
        @Override protected void done(){pending.remove(key,this);}
    }
    private Bitmap readTile(String key){
        Bitmap cached=images.get(key);
        if(cached!=null)return cached;
        if(closed||SystemClock.uptimeMillis()<blockedUntil)return null;
        try{
            Bitmap bitmap=source.read(key);
            if(bitmap!=null&&!closed)images.put(key,bitmap);
            return bitmap;
        }catch(Backoff limit){
            blockedUntil=Math.max(blockedUntil,SystemClock.uptimeMillis()+limit.ms);
        }catch(IOException|RuntimeException ignored){}
        return null;
    }
    private Future<Bitmap> requestTile(String key){
        Bitmap cached=images.get(key);
        if(cached!=null)return CompletableFuture.completedFuture(cached);
        TileRequest task=new TileRequest(key);
        TileRequest existing=pending.putIfAbsent(key,task);
        if(existing!=null)return existing;
        try{io.execute(task);}
        catch(RejectedExecutionException stopped){task.cancel(false);throw stopped;}
        return task;
    }
    private Frame load(Area area,int epoch,MapStyle requested){
        if(area.count()<1 || area.count()>48 || epoch!=generation.get())return null;
        LinkedHashMap<String,Future<Bitmap>> tasks=new LinkedHashMap<>();
        try{
            for(int j=area.top;j<area.bottom;j++)for(int i=area.left;i<area.right;i++){
                String key=area.key(i,j);
                if(tasks.containsKey(key))continue;
                tasks.put(key,requestTile(key));
            }
            HashMap<String,Bitmap> parts=new HashMap<>();
            for(Map.Entry<String,Future<Bitmap>> job:tasks.entrySet()){
                if(epoch!=generation.get())return null;
                parts.put(job.getKey(),job.getValue().get());
            }
            if(epoch!=generation.get() || parts.containsValue(null))return null;
            return compose(area,parts,requested);
        }catch(InterruptedException stopped){Thread.currentThread().interrupt();return null;}
        catch(ExecutionException|RejectedExecutionException|CancellationException ignored){return null;}
    }
    static Frame compose(Area area,Map<String,Bitmap> images,MapStyle style){
        for(int y=area.top;y<area.bottom;y++)for(int x=area.left;x<area.right;x++)
            if(images.get(area.key(x,y))==null)return null;
        Bitmap image=Bitmap.createBitmap((area.right-area.left)*256,(area.bottom-area.top)*256,Bitmap.Config.ARGB_8888);
        image.setDensity(Bitmap.DENSITY_NONE);
        Canvas dest=new Canvas(image);
        Rect rect=new Rect();
        for(int y=area.top;y<area.bottom;y++)for(int x=area.left;x<area.right;x++){
            int u=(x-area.left)*256,v=(y-area.top)*256;
            rect.set(u,v,u+256,v+256);
            dest.drawBitmap(images.get(area.key(x,y)),null,rect,null);
        }
        style.tint(image);
        return new Frame(area,image,style);
    }
    void close(){
        closed=true;invalidateRequest();
        main.removeCallbacksAndMessages(null);assembler.shutdownNow();io.shutdownNow();pending.clear();images.evictAll();
    }
}
