package dev.hop.gps;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.location.Location;
import android.view.View;
import android.view.MotionEvent;
import android.view.ViewGroup;
import android.widget.TextView;
import java.io.*;
import org.junit.*;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.shadows.ShadowAlertDialog;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,qualifiers="ru-rRU-w360dp-h800dp-xhdpi",shadows=ScreenTest.ProviderModel.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class ScreenTest {
    // Robolectric's standard shadow does not implement Android's test-provider API.
    // Model both ways a platform can refuse registration, and the normal success path.
    @Implements(android.location.LocationManager.class)
    public static class ProviderModel {
        static final java.util.Set<String> providers=new java.util.HashSet<>();
        static final java.util.Set<String> enabled=new java.util.HashSet<>();
        static boolean networkPresent,networkEnabled;
        static final java.util.List<Location> fixes=new java.util.ArrayList<>();
        static int denied;
        static int writes;
        @Implementation protected boolean isLocationEnabled(){return true;}
        @Implementation protected boolean hasProvider(String n){return providers.contains(n) || (networkPresent && n.equals("network"));}
        @Implementation protected void addTestProvider(String n,android.location.provider.ProviderProperties properties){
            if(denied==2)throw new SecurityException();
            if(denied!=1)providers.add(n);
        }
        @Implementation protected void setTestProviderEnabled(String n,boolean value){
            if(providers.contains(n) && value && denied!=3 && !(denied==4 && n.equals("network")))enabled.add(n);
            else enabled.remove(n);
        }
        @Implementation protected boolean isProviderEnabled(String n){
            return providers.contains(n)?enabled.contains(n):networkEnabled && n.equals("network");
        }
        @Implementation protected void removeTestProvider(String n){enabled.remove(n);providers.remove(n);}
        @Implementation protected void setTestProviderLocation(String n,Location p){
            if(!enabled.contains(n))throw new IllegalStateException("inactive test provider");
            assertEquals(n,p.getProvider());
            fixes.add(new Location(p));
            writes++;
        }
    }
    private static Bitmap localBitmap(){
        Bitmap bitmap=Bitmap.createBitmap(256,256,Bitmap.Config.ARGB_8888);
        bitmap.eraseColor(0xffe6ecdb);
        return bitmap;
    }
    private static Bitmap previewFile(String dir,String key)throws IOException{
        File file=new File(dir,key.replace('/','_')+".png");
        File folder=file.getParentFile();
        if(!folder.isDirectory() && !folder.mkdirs() && !folder.isDirectory())throw new IOException("Cache");
        if(!file.exists() || file.lastModified()+7L*86400000L<System.currentTimeMillis()){
            java.net.HttpURLConnection conn=(java.net.HttpURLConnection)
                new java.net.URL("https://tile.openstreetmap.org/"+key+".png").openConnection();
            conn.setRequestProperty("User-Agent","HopGPS/"+BuildConfig.VERSION_NAME+" (dev.hop.gps; Android preview)");
            conn.setUseCaches(true);conn.setConnectTimeout(5000);conn.setReadTimeout(8000);
            try{
                int code=conn.getResponseCode();
                if(code!=200){System.err.println("OSM HTTP status "+code);throw new IOException("HTTP "+code);}
                try(InputStream input=conn.getInputStream()){
                    byte[] data=input.readAllBytes();
                    if(data.length<8 || data[0]!=(byte)137 || data[1]!=80)throw new IOException("Invalid OSM image");
                    java.nio.file.Files.write(file.toPath(),data);
                }
            }catch(IOException ex){System.err.println(ex.toString());throw ex;}
            finally{conn.disconnect();}
        }
        try(InputStream in=new FileInputStream(file)){return OsmLayer.decodePng(in);}
    }
    private static void paintMap(View content, Bitmap image)throws Exception{
        AtlasView map=atlas(content);
        assertEquals(720,map.getWidth());assertEquals(1600,map.getHeight());
        Canvas canvas=new Canvas(image);
        content.draw(canvas);
        long end=System.nanoTime()+java.util.concurrent.TimeUnit.SECONDS.toNanos(25);
        while(!map.ready() && System.nanoTime()<end){
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper())
                .idleFor(java.time.Duration.ofMillis(35));
            Thread.sleep(24);
            content.draw(canvas);
            if(map.message()!=null && map.message().contains("повторить"))break;
        }
        assertTrue("No complete map: "+map.message(),map.ready());
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper())
                .idleFor(java.time.Duration.ofMillis(210));
        content.measure(View.MeasureSpec.makeMeasureSpec(image.getWidth(),View.MeasureSpec.EXACTLY),
                        View.MeasureSpec.makeMeasureSpec(image.getHeight(),View.MeasureSpec.EXACTLY));
        content.layout(0,0,image.getWidth(),image.getHeight());
        content.draw(canvas);
    }
    private static void chooseItem(String text){
        AlertDialog menu=ShadowAlertDialog.getLatestAlertDialog();
        assertTrue(menu.isShowing());
        android.widget.ListView actions=menu.getListView();
        int selected=-1;
        for(int i=0;i<actions.getCount();i++){
            if(actions.getItemAtPosition(i).toString().startsWith(text)){selected=i;break;}
        }
        assertTrue("Missing menu action "+text,selected>=0);
        actions.performItemClick(null,selected,selected);
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
    }
    private static void menuItem(View content,String text){
        assertTrue(find(content,"Старт").performLongClick());
        chooseItem(text);
    }
    @Before public void freshProcess(){
        OsmLayer.factory=context->key->localBitmap();
        ProviderModel.providers.clear();ProviderModel.enabled.clear();
        ProviderModel.networkPresent=ProviderModel.networkEnabled=false;ProviderModel.fixes.clear();
        ProviderModel.denied=0;ProviderModel.writes=0;
        // Robolectric creates a new application between methods, but retains our statics.
        State.prefs=null;State.listener=null;State.attach(null);State.running=false;
        State.m.stopRoute();State.m.route.clear();State.m.favorites.clear();
        State.init(RuntimeEnvironment.getApplication());
    }
    private static TextView find(View v,String label){
        if(v.getVisibility()!=View.VISIBLE)return null;
        if(v instanceof TextView && ((TextView)v).getText().toString().contains(label))return (TextView)v;
        if(v instanceof ViewGroup){
            ViewGroup group=(ViewGroup)v;
            for(int i=0;i<group.getChildCount();i++){
                TextView t=find(group.getChildAt(i),label);
                if(t!=null)return t;
            }
        }
        return null;
    }
    @Test public void initialScreenAndControls() throws Exception {
        String dirName=System.getProperty("hop.mapPreview");
        if(dirName!=null)OsmLayer.factory=context->key->previewFile(dirName,key);
        try(ActivityController<MainActivity> controller=Robolectric.buildActivity(MainActivity.class).setup()){
            Activity activity=controller.get();
            View content=activity.findViewById(android.R.id.content);
            content.measure(View.MeasureSpec.makeMeasureSpec(720,View.MeasureSpec.EXACTLY),
                            View.MeasureSpec.makeMeasureSpec(1600,View.MeasureSpec.EXACTLY));
            content.layout(0,0,720,1600);
            Bitmap image=Bitmap.createBitmap(720,1600,Bitmap.Config.ARGB_8888);
            paintMap(content,image);

            event(atlas(content),MotionEvent.ACTION_DOWN,224,635);
            event(atlas(content),MotionEvent.ACTION_UP,227,637);
            paintMap(content,image);
            assertEquals(224,atlas(content).camera.px(State.m.fixed),.01);
            assertEquals(635,atlas(content).camera.py(State.m.fixed),.01);
            assertEquals(MapStyle.HOP.ink,image.getPixel(224,635));
            File dir=new File(System.getProperty("hop.screens"));dir.mkdirs();
            try(OutputStream out=new FileOutputStream(new File(dir,"standard.png"))){
                assertTrue(image.compress(Bitmap.CompressFormat.PNG,100,out));
            }
            Motion.Point selected=State.m.fixed;
            assertEquals(MapStyle.HOP,atlas(content).style());
            assertEquals("Hop",activity.getString(R.string.app_name));
            menuItem(content,"Оформление");chooseItem("Anchor");
            paintMap(content,image);

            assertEquals(MapStyle.ANCHOR,atlas(content).style());
            assertSame(selected,State.m.fixed);
            assertEquals(0xffffffff,image.getPixel(224,635));
            try(OutputStream out=new FileOutputStream(new File(dir,"standard-anchor.png"))){
                assertTrue(image.compress(Bitmap.CompressFormat.PNG,100,out));
            }
            menuItem(content,"Оформление");chooseItem("Hop");
            paintMap(content,image);
            assertSame(selected,State.m.fixed);
            assertEquals(MapStyle.HOP.ink,image.getPixel(224,635));
            assertNotNull(find(content,"Старт"));
            assertNull(find(content,"На сетку"));
            assertNull(find(content,"Карта OSM"));
            assertNull(find(content,"км/ч"));
            assertNull(find(content,"Опции и GPX"));
            assertNull(find(content,"Маршрут"));
            assertNull(find(content,"Выбранная точка"));
            assertNull(find(content,State.m.fixed.label()));
            Motion.Point fixed=State.m.pos;
            menuItem(content,"Ввести координаты");
            AlertDialog coordinates=ShadowAlertDialog.getLatestAlertDialog();
            assertTrue(coordinates.isShowing());coordinates.dismiss();
            menuItem(content,"Маршрут");
            assertTrue(State.m.routeMode);
            assertNull(find(content,"км/ч"));
            menuItem(content,"Скорость");
            chooseItem("15 ");
            assertEquals(1,State.m.speedIndex);
            menuItem(content,"Ввести точку");
            AlertDialog dialog=ShadowAlertDialog.getLatestAlertDialog();
            assertTrue(dialog.isShowing());dialog.dismiss();
            menuItem(content,"Готово");
            State.m.route.addAll(Gpx.read(new FileInputStream(System.getProperty("hop.example"))));
            State.changed();
            menuItem(content,"Предпросмотр");
            atlas(content).zoomBy(1);atlas(content).zoomBy(1);
            State.m.tick(6.2);State.changed();
            assertEquals(1,State.m.next);
            assertNull(find(content,"Пауза"));
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper())
                .idleFor(java.time.Duration.ofMillis(64));
            image=Bitmap.createBitmap(720,1600,Bitmap.Config.ARGB_8888);
            content.requestLayout();
            content.measure(View.MeasureSpec.makeMeasureSpec(720,View.MeasureSpec.EXACTLY),
                            View.MeasureSpec.makeMeasureSpec(1600,View.MeasureSpec.EXACTLY));
            content.layout(0,0,720,1600);
            assertNotNull(find(content,"Старт").getLayout());
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(240));
            assertEquals(18,atlas(content).camera.zoom,.001);
            assertNull(find(content,State.m.pos.label()));
            paintMap(content,image);

            try(OutputStream out=new FileOutputStream(new File(dir,"standard-route.png"))){
                assertTrue(image.compress(Bitmap.CompressFormat.PNG,100,out));
            }
            menuItem(content,"Пауза");
            assertTrue(State.m.paused);
            menuItem(content,"Вернуться к точке");
            assertFalse(State.m.routeMode);assertSame(fixed,State.m.pos);
            assertEquals(5,State.m.route.size());
            State.m.route.clear();
            Location loc=State.location();
            assertTrue(loc.isMock()); assertTrue(loc.getExtras().getBoolean("hop_test"));
            assertFalse(State.running);
            menuItem(content,State.scoped()?"Приложение":"Проверить GPS");
            assertTrue(ShadowAlertDialog.getLatestAlertDialog().isShowing());
            ShadowAlertDialog.getLatestAlertDialog().dismiss();
        }
    }

    @Test public void deliveryChecksPermissionOrSelectedPackage() {
        android.app.Application context=RuntimeEnvironment.getApplication();
        State.init(context);
        assertEquals(Output.Method.SMALI,State.method);
        {
            for(int error=1;error<=3;error++){
                ProviderModel.denied=error;
                try{State.method.create().open(context);fail("Access should be refused");}
                catch(SecurityException expected){assertNotNull(expected.getMessage());}
                assertTrue(ProviderModel.providers.isEmpty());
                assertEquals(0,ProviderModel.writes);
            }
            ProviderModel.denied=0;
            SystemOutput.checkAccess(context);
            assertTrue(ProviderModel.providers.isEmpty());
            assertEquals(0,ProviderModel.writes);
            ProviderModel.networkPresent=true;
            Output gpsOnly=State.method.create();
            gpsOnly.open(context);
            assertEquals(java.util.Collections.singleton("gps"),ProviderModel.providers);
            gpsOnly.close();
            ProviderModel.networkEnabled=true;
            ProviderModel.denied=4;
            try{State.method.create().open(context);fail("Network enable failure must roll back GPS too");}
            catch(IllegalStateException expected){assertTrue(expected.getMessage().contains("network"));}
            assertTrue(ProviderModel.providers.isEmpty());
            assertTrue(ProviderModel.enabled.isEmpty());
            assertEquals(0,ProviderModel.writes);
        }
    }

    @Test public void scopedDeliveryOnlyTargetsChosenPackage(){
        android.app.Application context=RuntimeEnvironment.getApplication();
        assertTrue(State.setMethod(Output.Method.LSPOSED));
        java.util.ArrayList<Intent> outgoing=new java.util.ArrayList<>();
        android.content.ContextWrapper capture=new android.content.ContextWrapper(context){
            @Override public void sendBroadcast(Intent i){outgoing.add(i);}
        };
        State.target=State.DEMO;
        Output output=State.method.create();
        output.open(capture);
        Location sample=State.location();
        output.publish(sample);output.close();
        assertEquals(2,outgoing.size());
        Intent fix=outgoing.get(0);
        assertEquals(State.DEMO,fix.getPackage());
        assertEquals("dev.hop.gps.FIX",fix.getAction());
        assertTrue(ProviderModel.providers.isEmpty());assertEquals(0,ProviderModel.writes);
        assertTrue((fix.getFlags()&Intent.FLAG_RECEIVER_REGISTERED_ONLY)!=0);
        assertEquals(sample.getLatitude(),fix.getParcelableExtra("position",Location.class).getLatitude(),0);
        assertNull(outgoing.get(1).getParcelableExtra("position",Location.class));
    }

    @Test public void savedRouteIsRestored() {
        android.app.Application app=RuntimeEnvironment.getApplication();
        State.init(app);
        State.m.route.clear();
        State.m.place(new Motion.Point(50.091234,-14.0056));
        State.m.route.add(new Motion.Point(-5,12));State.m.route.add(new Motion.Point(42,-3));
        State.m.play();State.m.tick(1.0);State.save();
        assertEquals(State.json(State.m.route),app.getSharedPreferences("hop",0).getString("route",""));
        State.m.route.clear();State.prefs=null;State.init(app);
        assertEquals(50.091234,State.m.pos.lat,0);
        assertEquals(-14.0056,State.m.pos.lon,0);assertFalse(State.m.routeMode);
        assertEquals(2,State.m.route.size());
        assertEquals(-3,State.m.route.get(1).lon,0);
        State.m.route.clear();State.save();
    }

    private static AtlasView atlas(View v){
        if(v instanceof AtlasView)return (AtlasView)v;
        if(v instanceof ViewGroup){
            ViewGroup group=(ViewGroup)v;
            for(int i=0;i<group.getChildCount();i++){
                AtlasView result=atlas(group.getChildAt(i));
                if(result!=null)return result;
            }
        }
        return null;
    }
    private void event(AtlasView map,int action,float... positions){
        int n=positions.length/2;
        MotionEvent.PointerProperties[] props=new MotionEvent.PointerProperties[n];
        MotionEvent.PointerCoords[] coords=new MotionEvent.PointerCoords[n];
        for(int i=0;i<n;i++){
            props[i]=new MotionEvent.PointerProperties();
            props[i].id=i;props[i].toolType=MotionEvent.TOOL_TYPE_FINGER;
            coords[i]=new MotionEvent.PointerCoords();
            coords[i].x=positions[2*i];coords[i].y=positions[2*i+1];
            coords[i].pressure=1;coords[i].size=.4f;
        }
        MotionEvent e=MotionEvent.obtain(100,155,action,n,props,coords,0,0,1f,1f,0,0,android.view.InputDevice.SOURCE_TOUCHSCREEN,0);
        try{assertTrue(map.dispatchTouchEvent(e));}finally{e.recycle();}
    }
    @Test public void twoFingerMoveCanPinchAndCannotSelectOrAddPoint(){
        try(ActivityController<MainActivity> controller=Robolectric.buildActivity(MainActivity.class).setup()){
            View content=controller.get().findViewById(android.R.id.content);
            AtlasView map=atlas(content);
            content.measure(View.MeasureSpec.makeMeasureSpec(720,View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(1600,View.MeasureSpec.EXACTLY));
            content.layout(0,0,720,1600);
            Motion.Point fixed=State.m.fixed;
            Motion.Point anchor=map.camera.geo(200,510);
            event(map,MotionEvent.ACTION_DOWN,100,510);
            event(map,MotionEvent.ACTION_POINTER_DOWN | (1<<8),100,510,300,510);
            event(map,MotionEvent.ACTION_MOVE,160,590,360,590);
            assertEquals(260,map.camera.px(anchor),.01);assertEquals(590,map.camera.py(anchor),.01);
            assertEquals(16,map.camera.zoom,.001);
            event(map,MotionEvent.ACTION_MOVE,100,630,500,630);
            assertEquals(17,map.camera.zoom,.001);
            assertEquals(300,map.camera.px(anchor),.01);assertEquals(630,map.camera.py(anchor),.01);
            event(map,MotionEvent.ACTION_POINTER_UP | (1<<8),100,630,500,630);
            event(map,MotionEvent.ACTION_MOVE,130,650);
            event(map,MotionEvent.ACTION_UP,130,650);
            assertSame(fixed,State.m.fixed);
            assertEquals(330,map.camera.px(anchor),.01);
            menuItem(content,"Маршрут");
            event(map,MotionEvent.ACTION_DOWN,200,600);
            event(map,MotionEvent.ACTION_POINTER_DOWN | (1<<8),200,600,300,600);
            event(map,MotionEvent.ACTION_POINTER_UP,200,600,300,600);
            event(map,MotionEvent.ACTION_UP,300,600);
            assertTrue(State.m.route.isEmpty());
            event(map,MotionEvent.ACTION_DOWN,135,435);
            event(map,MotionEvent.ACTION_UP,135,435);
            assertEquals(1,State.m.route.size());
        }
    }
    @Test public void initialOsmZoomLimitsTrafficAndPreservesLocation(){
        MapCamera c=new MapCamera(3.5f);c.width=1272;c.height=2800;c.center(State.m.pos);
        Motion.Point picked=c.geo(213,1622);
        int level=OsmLayer.detailZoom(c);
        assertEquals(16,level);
        assertTrue(new OsmLayer.Area(c,level).count()<new OsmLayer.Area(c,level+1).count());
        assertEquals(213,c.px(picked),.01);assertEquals(1622,c.py(picked),.01);
        c.zoom=19;assertEquals(19,OsmLayer.detailZoom(c));
        c.zoom=15.6;assertEquals(16,OsmLayer.detailZoom(c));
    }
    @Test public void incompletePngCannotReplaceTheMap()throws Exception{
        ByteArrayOutputStream data=new ByteArrayOutputStream();
        assertTrue(localBitmap().compress(Bitmap.CompressFormat.PNG,100,data));
        byte[] all=data.toByteArray();
        assertEquals(256,OsmLayer.decodePng(new ByteArrayInputStream(all)).getWidth());
        assertThrows(IOException.class,()->OsmLayer.decodePng(new ByteArrayInputStream(all,0,all.length-5)));
        assertThrows(IOException.class,()->OsmLayer.decodePng(new ByteArrayInputStream(new byte[0])));
    }
    @Test public void themeSwitchAndPinSelectionRepaintWithoutNewRequests()throws Exception{
        java.util.concurrent.atomic.AtomicInteger reads=new java.util.concurrent.atomic.AtomicInteger();
        OsmLayer.factory=ctx->key->{reads.incrementAndGet();return localBitmap();};
        try(ActivityController<MainActivity> controller=Robolectric.buildActivity(MainActivity.class).setup()){
            View content=controller.get().findViewById(android.R.id.content);
            content.measure(View.MeasureSpec.makeMeasureSpec(720,View.MeasureSpec.EXACTLY),
                            View.MeasureSpec.makeMeasureSpec(1600,View.MeasureSpec.EXACTLY));
            content.layout(0,0,720,1600);
            AtlasView map=atlas(content);
            Bitmap image=Bitmap.createBitmap(720,1600,Bitmap.Config.ARGB_8888);
            paintMap(content,image);
            int n=reads.get();assertTrue(n>0);
            event(map,MotionEvent.ACTION_DOWN,224,635);event(map,MotionEvent.ACTION_UP,225,634);
            map.setStyle(MapStyle.ANCHOR);paintMap(content,image);
            assertEquals(n,reads.get());assertEquals(224,map.displayedCamera().px(State.m.pos),.01);
            assertEquals(635,map.displayedCamera().py(State.m.pos),.01);
        }
    }
    @Test public void neverComposeMapWithAHole(){
        MapCamera c=new MapCamera(2);c.width=720;c.height=1600;c.center(State.m.pos);
        OsmLayer.Area area=new OsmLayer.Area(c,16);
        java.util.Map<String,Bitmap> parts=new java.util.HashMap<>();
        assertTrue(area.count()>1);
        for(int i=area.left;i<area.right;i++)for(int j=area.top;j<area.bottom;j++){
            assertNull(OsmLayer.compose(area,parts,MapStyle.HOP));
            parts.put(area.key(i,j),localBitmap());
        }
        OsmLayer.Frame frame=OsmLayer.compose(area,parts,MapStyle.HOP);
        assertNotNull(frame);assertEquals(256*(area.right-area.left),frame.image.getWidth());
        assertEquals(256*(area.bottom-area.top),frame.image.getHeight());
    }
    @Test public void failingNetworkKeepsLastCompleteView()throws Exception{
        java.util.concurrent.atomic.AtomicBoolean offline=new java.util.concurrent.atomic.AtomicBoolean();
        OsmLayer.factory=context->key->{
            if(offline.get())throw new IOException("simulated network loss");
            return localBitmap();
        };
        try(ActivityController<MainActivity> controller=Robolectric.buildActivity(MainActivity.class).setup()){
            View content=controller.get().findViewById(android.R.id.content);
            AtlasView map=atlas(content);
            content.measure(View.MeasureSpec.makeMeasureSpec(720,View.MeasureSpec.EXACTLY),
                            View.MeasureSpec.makeMeasureSpec(1600,View.MeasureSpec.EXACTLY));
            content.layout(0,0,720,1600);
            Bitmap image=Bitmap.createBitmap(720,1600,Bitmap.Config.ARGB_8888);
            paintMap(content,image);
            offline.set(true);map.camera.zoom+=1;map.draw(new Canvas(image));
            for(int i=0;i<80 && (map.message()==null||!map.message().contains("повторить"));i++){
                org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(35));
                Thread.sleep(8);
            }
            map.draw(new Canvas(image));
            assertFalse(map.ready());assertNotNull(map.message());assertTrue(map.message().contains("повторить"));
            assertEquals(MapStyle.HOP.mapColor(0xffe6ecdb),image.getPixel(180,200));
            assertEquals(MapStyle.HOP.mapColor(0xffe6ecdb),image.getPixel(610,1300));
            offline.set(false);
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(3));
            assertTrue("Unexpected retry button after reconnect",map.message()==null||"Обновление карты…".equals(map.message()));
            paintMap(content,image);
            assertTrue(map.ready());assertNull(map.message());
        }
    }
    @Test public void stalledFirstZoomDoesNotBlockOrReplaceTheNewestMap()throws Exception{
        java.util.concurrent.CountDownLatch waiting=new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.CountDownLatch release=new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.atomic.AtomicBoolean first=new java.util.concurrent.atomic.AtomicBoolean(true);
        OsmLayer.factory=ctx->key->{
            if(key.startsWith("16/") && first.getAndSet(false)){
                waiting.countDown();
                try{if(!release.await(10,java.util.concurrent.TimeUnit.SECONDS))throw new IOException();}
                catch(InterruptedException stopped){Thread.currentThread().interrupt();throw new IOException(stopped);}
            }
            Bitmap image=localBitmap();
            if(key.startsWith("18/"))image.eraseColor(0xffaad3df);
            return image;
        };
        try(ActivityController<MainActivity> controller=Robolectric.buildActivity(MainActivity.class).setup()){
            View content=controller.get().findViewById(android.R.id.content);
            content.measure(View.MeasureSpec.makeMeasureSpec(720,View.MeasureSpec.EXACTLY),
                            View.MeasureSpec.makeMeasureSpec(1600,View.MeasureSpec.EXACTLY));
            content.layout(0,0,720,1600);
            AtlasView map=atlas(content);
            Bitmap image=Bitmap.createBitmap(720,1600,Bitmap.Config.ARGB_8888);
            map.draw(new Canvas(image));
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(120));
            assertTrue(waiting.await(2,java.util.concurrent.TimeUnit.SECONDS));
            map.camera.zoom=18;
            map.draw(new Canvas(image));
            for(int i=0;i<80&&!map.ready();i++){
                org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(35));
                Thread.sleep(14);map.draw(new Canvas(image));
            }
            assertTrue("Zoom 18 must not wait for a blocked zoom 16 tile",map.ready());
            assertCovered(image,MapStyle.HOP.mapColor(0xffaad3df));
            release.countDown();
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(250));
            map.draw(new Canvas(image));
            assertCovered(image,MapStyle.HOP.mapColor(0xffaad3df));
        }finally{release.countDown();}
    }
    @Test public void fitsDifferentWindowsDensitiesAndInsets(){
        int[][] cases={
            // width/height in pixels, dpi, left/top/right/bottom system insets, font scale percent
            {240,320,120,0,18,0,36,100},
            {320,480,160,0,24,0,48,150},
            {480,320,160,36,22,44,12,120},
            {600,1024,160,0,32,0,48,200},
            {720,1600,320,0,110,0,96,100},
            {1272,2800,560,0,145,0,120,120},
            {2800,1272,560,168,92,0,82,150},
            {1600,2560,320,0,72,0,110,100},
            {2560,1600,320,0,82,106,84,180},
            {1840,1840,420,0,78,0,112,150},
            {690,480,320,0,48,0,68,130},
            {420,880,240,26,54,10,75,180}
        };
        android.content.Context base=RuntimeEnvironment.getApplication();
        for(MapStyle style:MapStyle.values())for(int[] d:cases){
            android.content.res.Configuration config=new android.content.res.Configuration(base.getResources().getConfiguration());
            config.densityDpi=d[2];config.screenWidthDp=d[0]*160/d[2];config.screenHeightDp=d[1]*160/d[2];
            config.fontScale=d[7]/100f;
            config.orientation=d[0]>d[1]?2:1;
            android.content.Context ctx=new android.view.ContextThemeWrapper(base.createConfigurationContext(config),R.style.HopTheme);
            AtlasView map=new AtlasView(ctx);
            map.setStyle(style);
            MapHud hud=new MapHud(ctx,map);
            android.graphics.Insets in=android.graphics.Insets.of(d[3],d[4],d[5],d[6]);
            hud.dispatchApplyWindowInsets(new android.view.WindowInsets.Builder()
                    .setInsets(android.view.WindowInsets.Type.systemBars(),in).build());
            int w=View.MeasureSpec.makeMeasureSpec(d[0],View.MeasureSpec.EXACTLY);
            int h=View.MeasureSpec.makeMeasureSpec(d[1],View.MeasureSpec.EXACTLY);
            map.measure(w,h);map.layout(0,0,d[0],d[1]);hud.measure(w,h);hud.layout(0,0,d[0],d[1]);
            String name=d[0]+"x"+d[1]+" / "+d[2];
            assertEquals(name,d[2],ctx.getResources().getDisplayMetrics().densityDpi);
            assertEquals(name,5,hud.getChildCount());
            assertEquals(name,View.VISIBLE,hud.routeToggle.getVisibility());
            assertEquals(name,View.GONE,hud.routeScroll.getVisibility());
            android.graphics.Rect bounds=new android.graphics.Rect(d[3],d[4],d[0]-d[5],d[1]-d[6]);
            android.graphics.Rect button=new android.graphics.Rect(),credit=new android.graphics.Rect();
            hud.action.getHitRect(button);hud.credit.getHitRect(credit);
            android.graphics.Rect gear=new android.graphics.Rect(), toggle=new android.graphics.Rect();
            hud.settings.getHitRect(gear);
            hud.routeToggle.getHitRect(toggle);
            assertTrue(name+" gear "+gear,bounds.contains(gear));
            assertEquals(name,Ui.dp(ctx,48),gear.width());assertEquals(name,gear.width(),gear.height());
            assertTrue(name,gear.top-bounds.top<=Ui.dp(ctx,10));
            assertTrue(name,bounds.right-gear.right<=Ui.dp(ctx,10));
            assertFalse(name,android.graphics.Rect.intersects(button,gear));
            assertFalse(name,android.graphics.Rect.intersects(credit,gear));
            if(!toggle.isEmpty()){
                assertTrue(name+" toggle "+toggle,bounds.contains(toggle));
                assertTrue(name+" toggle below gear",toggle.top>=gear.bottom);
                assertFalse(name+" toggle vs button",android.graphics.Rect.intersects(toggle,button));
                assertFalse(name+" toggle vs credit",android.graphics.Rect.intersects(toggle,credit));
            }
            assertTrue(name+" button "+button,bounds.contains(button));
            assertTrue(name+" credit "+credit,bounds.contains(credit));
            assertTrue(name,button.height()>=Ui.dp(ctx,48));
            assertFalse(name,android.graphics.Rect.intersects(button,credit));
            assertTrue(name+" marker",map.camera.cy()+Ui.dp(ctx,11)<button.top);
            assertEquals(name,"Старт",hud.action.getText().toString());
            assertTrue(name+" text",hud.action.getPaint().measureText("Старт")<=button.width()-Ui.dp(ctx,38)+1);
            hud.action.setState(true);
            assertEquals(name,"Стоп",hud.action.getText().toString());

            // Route Mode side rail must fit inside safe bounds without overlapping gear, toggle, action, or credit
            hud.updateRouteBar(true,true,State.m);
            hud.measure(w,h);hud.layout(0,0,d[0],d[1]);
            assertEquals(name,View.VISIBLE,hud.routeScroll.getVisibility());
            android.graphics.Rect rail=new android.graphics.Rect();
            hud.routeScroll.getHitRect(rail);
            if(!rail.isEmpty()){
                assertTrue(name+" rail "+rail+" bounds "+bounds,bounds.contains(rail));
                assertFalse(name+" rail vs gear",android.graphics.Rect.intersects(rail,gear));
                assertFalse(name+" rail vs toggle",android.graphics.Rect.intersects(rail,toggle));
                assertFalse(name+" rail vs button",android.graphics.Rect.intersects(rail,button));
                assertFalse(name+" rail vs credit",android.graphics.Rect.intersects(rail,credit));
            }
        }
    }

    @Test public void switchingStyleIsPersistentAndLeavesActiveSessionUntouched(){
        try(ActivityController<MainActivity> controller=Robolectric.buildActivity(MainActivity.class).setup()){
            View content=controller.get().findViewById(android.R.id.content);
            AtlasView map=atlas(content);
            MapHud hud=(MapHud)((ViewGroup)map.getParent()).getChildAt(1);
            map.camera.zoom=13.75;
            map.focus(new Motion.Point(50,9));
            double x=map.camera.x,y=map.camera.y;
            Motion.Point point=State.m.fixed;
            State.m.route.add(new Motion.Point(48,9));
            State.m.route.add(new Motion.Point(49,10));
            State.running=true;State.changed();
            assertTrue(hud.settings.performClick());
            chooseItem("Оформление");
            assertEquals(0,ShadowAlertDialog.getLatestAlertDialog().getListView().getCheckedItemPosition());
            chooseItem("Anchor");
            assertEquals(MapStyle.ANCHOR,map.style());
            assertEquals(MapStyle.ANCHOR,MapStyle.read(State.prefs));
            assertEquals(0,hud.action.getRotation(),0);
            assertEquals("Стоп",hud.action.getText().toString());
            assertTrue(State.running);assertSame(point,State.m.fixed);
            assertEquals(2,State.m.route.size());
            assertEquals(x,map.camera.x,0);assertEquals(y,map.camera.y,0);
            assertEquals(13.75,map.camera.zoom,0);assertEquals(0,ProviderModel.writes);
            State.running=false;State.changed();
        }
        State.prefs=null;
        try(ActivityController<MainActivity> controller=Robolectric.buildActivity(MainActivity.class).setup()){
            View content=controller.get().findViewById(android.R.id.content);
            assertEquals(MapStyle.ANCHOR,atlas(content).style());
            menuItem(content,"Оформление");
            assertEquals(1,ShadowAlertDialog.getLatestAlertDialog().getListView().getCheckedItemPosition());
            chooseItem("Hop");
            assertEquals(MapStyle.HOP,MapStyle.read(State.prefs));
            assertEquals(-3,find(content,"Старт").getRotation(),0);
        }
    }

    @Test public void stylingDoesNotChangeCachedMapOrLabels(){
        MapCamera c=new MapCamera(2);c.width=128;c.height=150;c.center(State.m.pos);
        OsmLayer.Area area=new OsmLayer.Area(c,16);
        java.util.Map<String,Bitmap> parts=new java.util.HashMap<>();
        Bitmap raw=localBitmap();raw.eraseColor(0xffaad3df);
        for(int i=area.left;i<area.right;i++)for(int j=area.top;j<area.bottom;j++)parts.put(area.key(i,j),raw);
        assertEquals(0xffaba7eb,OsmLayer.compose(area,parts,MapStyle.HOP).image.getPixel(0,0));
        assertEquals(0xffa6d7dc,OsmLayer.compose(area,parts,MapStyle.ANCHOR).image.getPixel(0,0));
        assertEquals(0xffaad3df,raw.getPixel(0,0));
        for(MapStyle style:MapStyle.values())assertEquals(0xff222222,style.mapColor(0xff222222));
    }
    @Test public void gearOpensSettingsAndDoesNotStartGpsOrMoveThePin(){
        try(ActivityController<MainActivity> controller=Robolectric.buildActivity(MainActivity.class).setup()){
            View content=controller.get().findViewById(android.R.id.content);
            ViewGroup screen=(ViewGroup)atlas(content).getParent();
            MapHud hud=(MapHud)screen.getChildAt(1);
            Motion.Point fixed=State.m.fixed;
            assertEquals("Настройки",hud.settings.getContentDescription());
            assertTrue(hud.settings.performClick());
            chooseItem("Маршрут");
            assertTrue(State.m.routeMode);
            assertTrue(hud.settings.performClick());
            chooseItem("Вернуться к точке");
            assertFalse(State.m.routeMode);
            assertSame(fixed,State.m.fixed);assertFalse(State.running);
            assertNull(find(content,fixed.label()));
        }
    }
    @Test public void holdingMapOpensMenuWithoutChangingPoint(){
        try(ActivityController<MainActivity> controller=Robolectric.buildActivity(MainActivity.class).setup()){
            View content=controller.get().findViewById(android.R.id.content);
            Motion.Point fixed=State.m.fixed;
            AtlasView map=atlas(content);
            event(map,MotionEvent.ACTION_DOWN,110,325);
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper())
                .idleFor(java.time.Duration.ofMillis(android.view.ViewConfiguration.getLongPressTimeout()+80));
            event(map,MotionEvent.ACTION_UP,110,325);
            assertSame(fixed,State.m.fixed);
            assertTrue(ShadowAlertDialog.getLatestAlertDialog().isShowing());
            chooseItem("Маршрут");assertTrue(State.m.routeMode);
            assertTrue(State.m.route.isEmpty());assertFalse(State.running);
        }
    }

    @Test public void windowResizePreservesMarkerAndZoom(){
        try(ActivityController<MainActivity> controller=Robolectric.buildActivity(MainActivity.class).setup()){
            View content=controller.get().findViewById(android.R.id.content);
            Motion.Point fixed=State.m.fixed;
            AtlasView map=atlas(content);map.camera.zoom=13.6;
            for(int[] size:new int[][]{{720,1600},{1600,720},{640,720},{720,1600}}){
                content.measure(View.MeasureSpec.makeMeasureSpec(size[0],View.MeasureSpec.EXACTLY),
                                View.MeasureSpec.makeMeasureSpec(size[1],View.MeasureSpec.EXACTLY));
                content.layout(0,0,size[0],size[1]);
                assertEquals(size[0],map.getWidth());assertEquals(size[1],map.getHeight());
                assertEquals(13.6,map.camera.zoom,.0001);
                assertSame(fixed,State.m.fixed);
                assertEquals(0,map.camera.geo(size[0]/2.,map.camera.cy()).distance(fixed),.001);
                assertNull(find(content,fixed.label()));
            }
        }
    }

    @Test public void initialContactSurvivesZoomDragStartAndConfirmedMove(){
        ProviderModel.networkPresent=ProviderModel.networkEnabled=true;
        State.prefs.edit().putBoolean("asked",true).apply();
        try(ActivityController<MainActivity> controller=Robolectric.buildActivity(MainActivity.class).setup()){
            View content=controller.get().findViewById(android.R.id.content);
            AtlasView map=atlas(content);
            map.layout(0,0,720,1600);
            Canvas canvas=new Canvas(Bitmap.createBitmap(720,1600,Bitmap.Config.ARGB_8888));
            map.camera.zoom=17.45;
            event(map,MotionEvent.ACTION_DOWN,320,750);
            event(map,MotionEvent.ACTION_MOVE,270,636);
            event(map,MotionEvent.ACTION_UP,270,636);
            map.draw(canvas);
            Motion.Point picked=map.camera.geo(154.5,995.25);
            event(map,MotionEvent.ACTION_DOWN,154.5f,995.25f);
            event(map,MotionEvent.ACTION_MOVE,155,994);
            event(map,MotionEvent.ACTION_UP,157,993);
            assertEquals(0,picked.distance(State.m.fixed),.0001);
            assertTrue(find(content,"Старт").performClick());
            var ctrl=Robolectric.buildService(SimulationService.class).create();
            SimulationService svc=ctrl.get();
            svc.onStartCommand(new Intent(controller.get(),SimulationService.class),0,1);
            try {
                assertTrue(State.running);
                map.draw(canvas);
                assertEquals(154.5,map.camera.px(State.m.pos),.01);
                assertEquals(995.25,map.camera.py(State.m.pos),.01);
                assertEquals(State.scoped()?0:2,ProviderModel.writes);
                event(map,MotionEvent.ACTION_DOWN,582,313);
                event(map,MotionEvent.ACTION_UP,580,314);
                assertEquals(0,picked.distance(State.m.pos),.0001);
                ShadowAlertDialog.getLatestAlertDialog().getButton(AlertDialog.BUTTON_POSITIVE).performClick();
                org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
                map.draw(canvas);
                assertEquals(582,map.camera.px(State.m.pos),.01);
                assertEquals(313,map.camera.py(State.m.pos),.01);
                assertEquals(State.scoped()?0:4,ProviderModel.writes);
                org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper())
                    .idleFor(java.time.Duration.ofMillis(505));
                assertEquals(State.scoped()?0:8,ProviderModel.writes);
                for(int i=0;i<ProviderModel.writes;i+=2){
                    Location gps=ProviderModel.fixes.get(i),network=ProviderModel.fixes.get(i+1);
                    assertEquals("gps",gps.getProvider());assertEquals("network",network.getProvider());
                    Motion.Point expected=i==0?picked:State.m.fixed;
                    assertEquals(expected.lat,gps.getLatitude(),0);
                    assertEquals(expected.lon,gps.getLongitude(),0);
                    assertEquals(gps.getLatitude(),network.getLatitude(),0);
                    assertEquals(gps.getLongitude(),network.getLongitude(),0);
                    assertEquals(gps.getElapsedRealtimeNanos(),network.getElapsedRealtimeNanos());
                    assertEquals(gps.getTime(),network.getTime());
                    assertEquals(0,network.getSpeed(),0);assertFalse(network.hasBearing());
                    assertTrue(gps.isMock() && network.isMock());
                }
            } finally {svc.finishSession();ctrl.destroy();}
            assertTrue(ProviderModel.providers.isEmpty());
            assertTrue(ProviderModel.enabled.isEmpty());
        }
    }
    @Test public void routePointsDoNotRecenterOrMoveOnCancel(){
        try(ActivityController<MainActivity> controller=Robolectric.buildActivity(MainActivity.class).setup()){
            View content=controller.get().findViewById(android.R.id.content);
            menuItem(content,"Маршрут");
            AtlasView map=atlas(content);
            map.layout(0,0,720,1600);
            Canvas canvas=new Canvas(Bitmap.createBitmap(720,1600,Bitmap.Config.ARGB_8888));
            map.draw(canvas);
            event(map,MotionEvent.ACTION_DOWN,590,440);
            event(map,MotionEvent.ACTION_UP,588,445);
            map.draw(canvas);
            event(map,MotionEvent.ACTION_DOWN,146,810);
            event(map,MotionEvent.ACTION_CANCEL,146,810);
            assertEquals(1,State.m.route.size());
            event(map,MotionEvent.ACTION_DOWN,109,900);
            event(map,MotionEvent.ACTION_UP,106,898);
            map.draw(canvas);
            assertEquals(2,State.m.route.size());
            assertEquals(590,map.camera.px(State.m.route.get(0)),.01);
            assertEquals(440,map.camera.py(State.m.route.get(0)),.01);
            assertEquals(109,map.camera.px(State.m.route.get(1)),.01);
            assertEquals(900,map.camera.py(State.m.route.get(1)),.01);
        }
    }
    @Test public void methodChoiceIsPersistentExclusiveAndDoesNotStartGps(){
        try(ActivityController<MainActivity> controller=Robolectric.buildActivity(MainActivity.class).setup()){
            View content=controller.get().findViewById(android.R.id.content);
            Motion.Point original=State.m.fixed;
            assertEquals(Output.Method.SMALI,State.method);
            menuItem(content,"Метод");
            assertEquals(0,ShadowAlertDialog.getLatestAlertDialog().getListView().getCheckedItemPosition());
            chooseItem("LSPosed");
            assertEquals(Output.Method.LSPOSED,State.method);
            ShadowAlertDialog.getLatestAlertDialog().dismiss();
            assertFalse(State.running);assertSame(original,State.m.fixed);
            assertTrue(ProviderModel.providers.isEmpty());assertEquals(0,ProviderModel.writes);
            menuItem(content,"Приложение");
            ShadowAlertDialog.getLatestAlertDialog().dismiss();
        }
        State.prefs=null;
        try(ActivityController<MainActivity> controller=Robolectric.buildActivity(MainActivity.class).setup()){
            View content=controller.get().findViewById(android.R.id.content);
            assertTrue(State.scoped());
            menuItem(content,"Метод");
            assertEquals(1,ShadowAlertDialog.getLatestAlertDialog().getListView().getCheckedItemPosition());
            chooseItem("Smali");
            assertFalse(State.scoped());
            assertEquals("SMALI",State.prefs.getString("method",""));
            menuItem(content,"Проверить GPS");
            ShadowAlertDialog.getLatestAlertDialog().dismiss();
            assertTrue(ProviderModel.providers.isEmpty());assertFalse(State.running);
        }
    }

    @Test public void cannotSwapOutputDuringSessionAndNextStartUsesNewSelection(){
        android.app.Application context=RuntimeEnvironment.getApplication();
        for(Output.Method method:new Output.Method[]{Output.Method.LSPOSED,Output.Method.SMALI}){
            assertTrue(State.setMethod(method));
            ProviderModel.writes=0;
            var ctrl=Robolectric.buildService(SimulationService.class).create();
            SimulationService service=ctrl.get();
            service.onStartCommand(new Intent(context,SimulationService.class),0,1);
            try{
                assertTrue(State.running);
                assertFalse(State.setMethod(method==Output.Method.SMALI?Output.Method.LSPOSED:Output.Method.SMALI));
                assertSame(method,State.method);
                org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(505));
                if(method==Output.Method.LSPOSED){
                    assertTrue(ProviderModel.providers.isEmpty());assertEquals(0,ProviderModel.writes);
                }else{
                    assertTrue(ProviderModel.enabled.contains("gps"));assertTrue(ProviderModel.writes>=3);
                }
            }finally{service.finishSession();ctrl.destroy();}
            assertFalse(State.running);assertTrue(ProviderModel.providers.isEmpty());
        }
    }

    private static void assertCovered(Bitmap image,int expected){
        for(int x:new int[]{3,image.getWidth()-4})for(int y:new int[]{3,image.getHeight()-4})
            assertEquals("Uncovered edge at "+x+","+y,expected,image.getPixel(x,y));
    }
    private void zoomOutFourTimes(AtlasView map){
        event(map,MotionEvent.ACTION_DOWN,100,800);
        event(map,MotionEvent.ACTION_POINTER_DOWN | (1<<8),100,800,620,800);
        event(map,MotionEvent.ACTION_MOVE,295,800,425,800);
        event(map,MotionEvent.ACTION_POINTER_UP | (1<<8),295,800,425,800);
        event(map,MotionEvent.ACTION_UP,295,800);
    }
    @Test public void zoomOutKeepsFullMapDuringDelay()throws Exception{
        delayedZoom(false);
    }
    @Test public void zoomInDoesNotMagnifyOldStreetsWhileLoading()throws Exception{
        delayedZoom(true);
    }
    private void delayedZoom(boolean zoomIn)throws Exception{
        java.util.concurrent.CountDownLatch gate=new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.CountDownLatch requested=new java.util.concurrent.CountDownLatch(1);
        int goal=zoomIn?19:14;
        OsmLayer.factory=ctx->key->{
            if(key.startsWith(goal+"/")){
                requested.countDown();
                try{if(!gate.await(8,java.util.concurrent.TimeUnit.SECONDS))throw new IOException();}
                catch(InterruptedException stopped){Thread.currentThread().interrupt();throw new IOException(stopped);}
                Bitmap b=localBitmap();b.eraseColor(0xffaad3df);return b;
            }
            return localBitmap();
        };
        try(ActivityController<MainActivity> controller=Robolectric.buildActivity(MainActivity.class).setup()){
            View content=controller.get().findViewById(android.R.id.content);
            content.measure(View.MeasureSpec.makeMeasureSpec(720,View.MeasureSpec.EXACTLY),
                            View.MeasureSpec.makeMeasureSpec(1600,View.MeasureSpec.EXACTLY));
            content.layout(0,0,720,1600);
            AtlasView map=atlas(content);
            Bitmap image=Bitmap.createBitmap(720,1600,Bitmap.Config.ARGB_8888);
            paintMap(content,image);
            Motion.Point fixed=State.m.fixed;
            if(zoomIn){
                event(map,MotionEvent.ACTION_DOWN,325,800);
                event(map,MotionEvent.ACTION_POINTER_DOWN | (1<<8),325,800,395,800);
                event(map,MotionEvent.ACTION_MOVE,80,800,640,800);
                event(map,MotionEvent.ACTION_POINTER_UP | (1<<8),80,800,640,800);
                event(map,MotionEvent.ACTION_UP,80,800);
            }else zoomOutFourTimes(map);
            map.draw(new Canvas(image));
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(120));
            assertTrue(requested.await(2,java.util.concurrent.TimeUnit.SECONDS));
            map.draw(new Canvas(image));
            assertFalse(map.ready());assertEquals(goal,map.camera.zoom,.001);
            if(zoomIn)assertEquals(16.5,map.displayedCamera().zoom,.001);
            else assertTrue(map.displayedCamera().zoom>14);
            assertCovered(image,MapStyle.HOP.mapColor(0xffe6ecdb));
            assertSame(fixed,State.m.fixed);
            gate.countDown();
            paintMap(content,image);
            assertSame(map.camera,map.displayedCamera());
            assertEquals(goal,map.displayedCamera().zoom,.001);
            map.draw(new Canvas(image));
            assertCovered(image,MapStyle.HOP.mapColor(0xffaad3df));
        }finally{gate.countDown();}
    }
    @Test public void tapUsesDisplayedProjectionWhileLargerAreaIsUnavailable()throws Exception{
        java.util.concurrent.atomic.AtomicBoolean offline=new java.util.concurrent.atomic.AtomicBoolean();
        OsmLayer.factory=ctx->key->{
            if(offline.get())throw new IOException();
            return localBitmap();
        };
        try(ActivityController<MainActivity> controller=Robolectric.buildActivity(MainActivity.class).setup()){
            View content=controller.get().findViewById(android.R.id.content);
            content.measure(View.MeasureSpec.makeMeasureSpec(720,View.MeasureSpec.EXACTLY),
                            View.MeasureSpec.makeMeasureSpec(1600,View.MeasureSpec.EXACTLY));
            content.layout(0,0,720,1600);
            AtlasView map=atlas(content);
            Bitmap image=Bitmap.createBitmap(720,1600,Bitmap.Config.ARGB_8888);
            paintMap(content,image);
            offline.set(true);
            zoomOutFourTimes(map);map.draw(new Canvas(image));
            assertCovered(image,MapStyle.HOP.mapColor(0xffe6ecdb));
            Motion.Point expected=map.displayedCamera().geo(149,512);
            assertTrue(expected.distance(map.camera.geo(149,512))>25);
            event(map,MotionEvent.ACTION_DOWN,149,512);event(map,MotionEvent.ACTION_UP,150,513);
            map.draw(new Canvas(image));
            assertEquals(0,expected.distance(State.m.fixed),.0001);
            assertEquals(149,map.displayedCamera().px(State.m.pos),.01);
            assertEquals(512,map.displayedCamera().py(State.m.pos),.01);
            assertCovered(image,MapStyle.HOP.mapColor(0xffe6ecdb));
        }
    }

    @Test public void activePinNeedsConfirmation(){
        try(ActivityController<MainActivity> controller=Robolectric.buildActivity(MainActivity.class).setup()){
            View content=controller.get().findViewById(android.R.id.content);
            State.running=true;State.changed();
            Motion.Point original=State.m.pos;
            AtlasView map=atlas(content);
            map.focus(new Motion.Point(48.5,12.25));map.performClick();
            AlertDialog d=ShadowAlertDialog.getLatestAlertDialog();
            assertTrue(d.isShowing());assertSame(original,State.m.pos);
            d.getButton(AlertDialog.BUTTON_NEGATIVE).performClick();
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
            assertSame(original,State.m.pos);
            map.performClick();d=ShadowAlertDialog.getLatestAlertDialog();
            d.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
            assertEquals(48.5,State.m.fixed.lat,.000001);assertEquals(12.25,State.m.fixed.lon,.000001);
            State.running=false;
        }
    }
    @Test public void simulatorStartsAndStops(){
        android.app.Application context=RuntimeEnvironment.getApplication();
        org.robolectric.android.controller.ServiceController<SimulationService> ctrl=
            Robolectric.buildService(SimulationService.class).create();
        SimulationService svc=ctrl.get();
        svc.onStartCommand(new Intent(context,SimulationService.class),0,1);
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        assertTrue(State.running);
        assertSame(svc,State.service());
        assertEquals(250,SimulationService.INTERVAL_MS);
        Location before=State.location();
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper())
            .idleFor(java.time.Duration.ofSeconds(2));
        Location after=State.location();
        assertTrue(after.getElapsedRealtimeNanos()>before.getElapsedRealtimeNanos());
        assertEquals(before.getLatitude(),after.getLatitude(),0);
        assertEquals(before.getLongitude(),after.getLongitude(),0);
        assertEquals(0f,after.getSpeed(),0);assertFalse(after.hasBearing());
        if(!State.scoped()){
            assertEquals(java.util.Collections.singleton("gps"),ProviderModel.enabled);
            assertTrue(ProviderModel.writes>=8);
        }
        svc.finishSession();
        assertTrue(ProviderModel.providers.isEmpty());
        ctrl.destroy();
        assertFalse(State.running);assertNull(State.service());
    }

    @Test public void vectorStylesGlyphsAndIconsAreComplete() throws Exception {
        for (MapStyle style : MapStyle.values()) {
            String raw = VectorStyle.build(style);
            org.json.JSONObject root = new org.json.JSONObject(raw);
            assertEquals(8, root.getInt("version"));
            assertTrue(root.getString("glyphs").contains("tiles.versatiles.org"));
            assertFalse(raw.contains("openfreemap.org"));
            org.json.JSONObject osm = root.getJSONObject("sources").getJSONObject(VectorStyle.SOURCE_ID);
            assertEquals("vector", osm.getString("type"));
            assertEquals(14, osm.getInt("maxzoom"));
            assertEquals(VectorStyle.PRIMARY_TILES, osm.getJSONArray("tiles").getString(0));
            org.json.JSONArray layers = root.getJSONArray("layers");
            assertTrue(layers.length() >= 35);
            java.util.Set<String> ids = new java.util.HashSet<>();
            java.util.Set<String> sourceLayers = new java.util.HashSet<>();
            for (int i = 0; i < layers.length(); i++) {
                org.json.JSONObject layer = layers.getJSONObject(i);
                assertTrue("Duplicate layer id", ids.add(layer.getString("id")));
                if (layer.has("source-layer")) sourceLayers.add(layer.getString("source-layer"));
            }
            assertTrue(sourceLayers.contains("ocean"));
            assertTrue(sourceLayers.contains("water_polygons"));
            assertTrue(sourceLayers.contains("land"));
            assertTrue(sourceLayers.contains("buildings"));
            assertTrue(sourceLayers.contains("streets"));
            assertTrue(sourceLayers.contains("street_labels"));
            assertTrue(sourceLayers.contains("addresses"));
            assertTrue(sourceLayers.contains("place_labels"));
            assertTrue(sourceLayers.contains("pois"));

            Bitmap pin = MapIcons.pin(style);
            Bitmap arrow = MapIcons.routeArrow(style);
            assertEquals(MapIcons.DENSITY_DPI, pin.getDensity());
            assertEquals(MapIcons.DENSITY_DPI, arrow.getDensity());
            assertTrue(pin.getWidth() >= 128 && arrow.getWidth() >= 144);
        }
        android.content.res.AssetManager assets = RuntimeEnvironment.getApplication().getAssets();
        for (String font : new String[]{"noto_sans_regular", "noto_sans_bold"}) {
            for (String range : new String[]{"0-255", "256-511", "1024-1279", "1280-1535", "8192-8447"}) {
                try (InputStream in = assets.open("glyphs/" + font + "/" + range + ".pbf")) {
                    assertTrue(in.readAllBytes().length > 10000);
                }
            }
        }
    }

    @Test public void antimeridianAndInvalidCoordsAreWrappedSafely() {
        assertEquals(-175.0, AtlasView.wrapLon(185.0), 1e-9);
        assertEquals(170.0, AtlasView.wrapLon(-190.0), 1e-9);
        assertEquals(180.0, AtlasView.wrapLon(180.0), 1e-9);
        assertEquals(-180.0, AtlasView.wrapLon(-180.0), 1e-9);
        assertEquals(0.0, AtlasView.wrapLon(Double.NaN), 1e-9);
        Motion.Point p = AtlasView.safePoint(95.0, 542.5);
        assertEquals(MapCamera.MAX_LAT, p.lat, 1e-9);
        assertEquals(-177.5, p.lon, 1e-9);
    }

    @Test public void allSevenEnglishThemesSwitchAndRenderMenuCleanly() {
        String[] expected = {"Hop", "Anchor", "Stroke", "Mirage", "Shift", "Moss", "Flip"};
        assertEquals(expected.length, MapStyle.values().length);
        try (ActivityController<MainActivity> controller = Robolectric.buildActivity(MainActivity.class).setup()) {
            View content = controller.get().findViewById(android.R.id.content);
            AtlasView map = atlas(content);
            MapHud hud = (MapHud) ((ViewGroup) map.getParent()).getChildAt(1);
            for (int i = 0; i < expected.length; i++) {
                assertEquals(expected[i], MapStyle.values()[i].label);
                assertTrue(hud.settings.performClick());
                AlertDialog settingsDlg = ShadowAlertDialog.getLatestAlertDialog();
                assertTrue(settingsDlg.isShowing());
                // Exercise custom SettingsUi menu row inflation for every theme including dark Mirage
                android.widget.ListView menuList = settingsDlg.getListView();
                for (int r = 0; r < menuList.getCount(); r++) {
                    assertNotNull(menuList.getAdapter().getView(r, null, menuList));
                }
                chooseItem("Оформление");
                AlertDialog themeDlg = ShadowAlertDialog.getLatestAlertDialog();
                android.widget.ListView themeList = themeDlg.getListView();
                assertEquals(7, themeList.getCount());
                for (int t = 0; t < themeList.getCount(); t++) {
                    assertNotNull(themeList.getAdapter().getView(t, null, themeList));
                }
                chooseItem(expected[i]);
                assertEquals(MapStyle.values()[i], map.style());
                assertEquals(MapStyle.values()[i], MapStyle.read(State.prefs));
            }
            assertTrue(MapStyle.MIRAGE.dark);
            assertFalse(MapStyle.HOP.dark);
        }
    }

    @Test public void allSixLocalesResolveAndSwitchCleanly() {
        AppLocale[] locales = AppLocale.values();
        assertEquals(7, locales.length);
        android.content.Context app = RuntimeEnvironment.getApplication();
        String[][] expectedStart = {
                {"en", "Start"}, {"ru", "Старт"}, {"de", "Start"},
                {"es", "Iniciar"}, {"fr", "Démarrer"}, {"zh-CN", "开始"}
        };
        try {
            for (int i = 0; i < expectedStart.length; i++) {
                AppLocale loc = locales[i + 1];
                assertEquals(expectedStart[i][0], loc.tag);
                loc.save(State.prefs);
                assertEquals(loc, AppLocale.read(State.prefs));
                android.content.Context wrapped = AppLocale.wrap(app);
                assertEquals(loc.tag, expectedStart[i][1], wrapped.getString(R.string.action_start));
                assertFalse(wrapped.getString(R.string.action_stop).isEmpty());
                assertFalse(wrapped.getString(R.string.settings_title).isEmpty());
                assertFalse(wrapped.getString(R.string.menu_language).isEmpty());
                String retryKey = wrapped.getString(R.string.map_retry_keyword);
                assertTrue(loc.tag, wrapped.getString(R.string.map_unavailable_retry).contains(retryKey));
                assertTrue(loc.tag, wrapped.getString(R.string.map_update_retry).contains(retryKey));
                assertFalse(wrapped.getString(R.string.rail_speed_cd, "15").isEmpty());
                assertFalse(wrapped.getString(R.string.route_length_sub, "1.20 km", 4).isEmpty());
                assertFalse(wrapped.getString(R.string.help_lsposed, State.DEMO).isEmpty());
                assertFalse(wrapped.getString(R.string.help_smali).isEmpty());
                assertFalse(wrapped.getString(R.string.menu_interval).isEmpty());
                assertFalse(wrapped.getString(R.string.interval_unit, 250).isEmpty());
                assertFalse(wrapped.getString(R.string.interval_range_error, 50, 5000).isEmpty());
                assertFalse(wrapped.getString(R.string.menu_star_title).isEmpty());
                assertFalse(wrapped.getString(R.string.menu_star_hint).isEmpty());
                assertTrue(wrapped.getString(R.string.err_enable_provider_failed, "network").contains("network"));
                for (MapStyle style : MapStyle.values()) {
                    assertFalse(style.subtitle(wrapped).isEmpty());
                }
            }
            AppLocale.SYSTEM.save(State.prefs);
            try (ActivityController<MainActivity> controller = Robolectric.buildActivity(MainActivity.class).setup()) {
                View content = controller.get().findViewById(android.R.id.content);
                menuItem(content, "Язык");
                AlertDialog langDlg = ShadowAlertDialog.getLatestAlertDialog();
                assertTrue(langDlg.isShowing());
                assertEquals(7, langDlg.getListView().getCount());
                chooseItem("English");
                assertEquals(AppLocale.EN, AppLocale.read(State.prefs));
            }
        } finally {
            AppLocale.SYSTEM.save(State.prefs);
        }
    }

    @Test public void routeModeSideRailControlsWorkEndToEnd() {
        try (ActivityController<MainActivity> controller = Robolectric.buildActivity(MainActivity.class).setup()) {
            View content = controller.get().findViewById(android.R.id.content);
            content.measure(View.MeasureSpec.makeMeasureSpec(720, View.MeasureSpec.EXACTLY),
                            View.MeasureSpec.makeMeasureSpec(1600, View.MeasureSpec.EXACTLY));
            content.layout(0, 0, 720, 1600);
            AtlasView map = atlas(content);
            MapHud hud = (MapHud) ((ViewGroup) map.getParent()).getChildAt(1);

            assertEquals(View.GONE, hud.routeScroll.getVisibility());
            menuItem(content, "Маршрут");
            assertTrue(State.m.routeMode);
            assertEquals(View.VISIBLE, hud.routeScroll.getVisibility());
            assertFalse(hud.routeUndo.isEnabled());
            assertFalse(hud.routePlay.isEnabled());
            assertFalse(hud.routeExport.isEnabled());

            // Speed cycle + long-press editor
            assertEquals(0, State.m.speedIndex);
            assertTrue(hud.routeSpeed.performClick());
            assertEquals(1, State.m.speedIndex);
            assertTrue(hud.routeSpeed.performClick());
            assertEquals(2, State.m.speedIndex);
            assertTrue(hud.routeSpeed.performClick());
            assertEquals(0, State.m.speedIndex);
            assertTrue(hud.routeSpeed.performLongClick());
            AlertDialog speedDlg = ShadowAlertDialog.getLatestAlertDialog();
            assertTrue(speedDlg.isShowing());
            speedDlg.dismiss();

            // Add 2 points by tapping map
            event(map, MotionEvent.ACTION_DOWN, 200, 500);
            event(map, MotionEvent.ACTION_UP, 200, 500);
            event(map, MotionEvent.ACTION_DOWN, 420, 820);
            event(map, MotionEvent.ACTION_UP, 420, 820);
            assertEquals(2, State.m.route.size());
            assertTrue(hud.routeUndo.isEnabled());
            assertTrue(hud.routePlay.isEnabled());
            assertTrue(hud.routeExport.isEnabled());

            // Finish editing & resume editing via side rail Add/Check button
            assertTrue(hud.routeAdd.performClick());
            assertTrue(hud.routeAdd.performClick());

            // Loop toggle
            assertFalse(State.m.loop);
            assertTrue(hud.routeLoop.performClick());
            assertTrue(State.m.loop);
            assertTrue(hud.routeLoop.performClick());
            assertFalse(State.m.loop);

            // Preview / Pause / Resume via side rail
            assertTrue(hud.routePlay.performClick());
            assertTrue(State.m.next >= 0 && !State.m.paused);
            assertTrue(hud.routePlay.performClick());
            assertTrue(State.m.paused);
            assertTrue(hud.routePlay.performClick());
            assertFalse(State.m.paused);

            // Undo last point
            assertTrue(hud.routeUndo.performClick());
            assertEquals(1, State.m.route.size());
            assertFalse(hud.routeExport.isEnabled());

            // Long-press undo to clear route
            assertTrue(hud.routeUndo.performLongClick());
            AlertDialog clearDlg = ShadowAlertDialog.getLatestAlertDialog();
            assertTrue(clearDlg.isShowing());
            clearDlg.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
            assertTrue(State.m.route.isEmpty());
            assertFalse(hud.routeUndo.isEnabled());

            // Back to Point via quick routeToggle button below Settings gear
            assertTrue(hud.routeToggle.performClick());
            assertFalse(State.m.routeMode);
            assertEquals(View.GONE, hud.routeScroll.getVisibility());
            assertTrue(hud.routeToggle.performClick());
            assertTrue(State.m.routeMode);
            assertEquals(View.VISIBLE, hud.routeScroll.getVisibility());
            assertTrue(hud.routeToggle.performClick());
            assertFalse(State.m.routeMode);
            assertEquals(View.GONE, hud.routeScroll.getVisibility());
        }
    }

    @Test public void intervalSettingGithubStarAndMetroParsingWork() {
        try {
            assertEquals(250, State.intervalMs);
            try (ActivityController<MainActivity> controller = Robolectric.buildActivity(MainActivity.class).setup()) {
                View content = controller.get().findViewById(android.R.id.content);
                AtlasView map = atlas(content);
                MapHud hud = (MapHud) ((ViewGroup) map.getParent()).getChildAt(1);
                assertTrue(hud.settings.performClick());
                AlertDialog menu = ShadowAlertDialog.getLatestAlertDialog();
                android.widget.ListView list = menu.getListView();
                // Last item in Settings must be the GitHub Star prompt
                String lastItem = list.getItemAtPosition(list.getCount() - 1).toString();
                assertTrue("Expected GitHub star row at bottom, got: " + lastItem, lastItem.contains("GitHub"));
                assertNotNull(list.getAdapter().getView(list.getCount() - 1, null, list));
                chooseItem("Интервал обновления");
                chooseItem("500");
                assertEquals(500, State.intervalMs);
            }
            State.prefs = null;
            State.init(RuntimeEnvironment.getApplication());
            assertEquals(500, State.intervalMs);

            // Metro overlay Overpass parser, color normalization, exit number cleanup, and glyph bitmap
            String sampleJson = "{\"elements\":["
                    + "{\"type\":\"node\",\"lat\":55.757,\"lon\":37.615,\"tags\":{\"railway\":\"station\",\"station\":\"subway\",\"name\":\"Охотный ряд\",\"colour\":\"red\"}},"
                    + "{\"type\":\"node\",\"lat\":55.756,\"lon\":37.616,\"tags\":{\"railway\":\"subway_entrance\",\"ref\":\"Выход 7\",\"colour\":\"lightblue\"}},"
                    + "{\"type\":\"node\",\"lat\":55.755,\"lon\":37.617,\"tags\":{\"railway\":\"subway_entrance\",\"ref\":\"3;4\",\"colour\":\"#00897B\"}}"
                    + "]}";
            java.util.List<MetroOverlay.Item> items = MetroOverlay.parseOverpass(sampleJson);
            assertEquals(3, items.size());
            assertFalse(items.get(0).exit);
            assertEquals("#e53935", items.get(0).color);
            assertTrue(items.get(1).exit);
            assertEquals("7", items.get(1).label);
            assertEquals("#00acc1", items.get(1).color);
            assertEquals("3", items.get(2).label);
            assertEquals("#00897b", items.get(2).color);
            Bitmap metro = MapIcons.metroGlyph();
            assertEquals(MapIcons.DENSITY_DPI, metro.getDensity());
            assertTrue(metro.getWidth() >= 64);
        } finally {
            State.intervalMs = State.DEFAULT_INTERVAL_MS;
            State.save();
        }
    }
}
