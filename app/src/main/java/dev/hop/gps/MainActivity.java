package dev.hop.gps;

import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.*;
import android.text.InputType;
import android.view.*;
import android.widget.*;
import java.util.*;
import static dev.hop.gps.Ui.*;

public final class MainActivity extends Activity {
    private static final int IMPORT=12, EXPORT=13;
    private static final int FULL=-1, WRAP=-2;
    private final Motion m=State.m;
    private final Handler h=new Handler(Looper.getMainLooper());
    private MapHud.ActionButton start;
    private AtlasView atlas;
    private MapHud hud;
    private boolean editing,starting;
    private long time;
    private boolean previewScheduled;
    private final Runnable preview=new Runnable(){
        @Override public void run() {
            previewScheduled=false;
            if(!State.running && m.routeMode && m.next>=0 && !m.paused) {
                long now=SystemClock.elapsedRealtime();
                m.tick(Math.min(.25,(now-time)/1000d));
                render();
            }
        }
    };
    @Override protected void attachBaseContext(Context base){
        super.attachBaseContext(AppLocale.wrap(base));
    }
    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        State.init(this);
        if(!State.running && b==null) m.showRoute(false);
        else if(!State.running && b!=null && b.getBoolean("routeMode")!=m.routeMode) m.showRoute(b.getBoolean("routeMode"));
        editing=m.routeMode && b!=null && b.getBoolean("editing");
        FrameLayout screen=new FrameLayout(this);
        atlas=new AtlasView(this,point->select(point,false));
        atlas.restore(b);
        atlas.onCreate(b);
        screen.addView(atlas,new FrameLayout.LayoutParams(FULL,FULL));
        hud=new MapHud(this,atlas);
        screen.addView(hud,new FrameLayout.LayoutParams(FULL,FULL));
        applySystemBars(atlas.style());
        hud.settings.setOnClickListener(v->menu());
        hud.routeToggle.setOnClickListener(v->switchMode(!m.routeMode));
        start=hud.action;
        start.setOnClickListener(v->toggle());
        start.setOnLongClickListener(v->{menu();return true;});
        atlas.setOnLongClickListener(v->{menu();return true;});
        atlas.setOnContextClickListener(v->{menu();return true;});
        hud.credit.setOnClickListener(v->open(new Intent(Intent.ACTION_VIEW,Uri.parse("https://www.openstreetmap.org/copyright"))));
        wireRouteBar();
        setContentView(screen);
    }
    private void wireRouteBar(){
        hud.routeSpeed.setOnClickListener(v->{
            m.speedIndex=(m.speedIndex+1)%3;
            State.save();
        });
        hud.routeSpeed.setOnLongClickListener(v->{speedDialog();return true;});
        hud.routeAdd.setOnClickListener(v->{
            if(editing){editing=false;State.save();}
            else editRoute();
        });
        hud.routeUndo.setOnClickListener(v->{
            if(!m.route.isEmpty()){m.stopRoute();undo();}
        });
        hud.routeUndo.setOnLongClickListener(v->{
            if(!m.route.isEmpty()){
                confirmReplace(getString(R.string.route_clear_confirm),()->{
                    m.stopRoute();m.route.clear();editing=false;State.save();
                });
            }
            return true;
        });
        hud.routeLoop.setOnClickListener(v->{
            m.loop=!m.loop;
            State.save();
        });
        hud.routePlay.setOnClickListener(v->{
            if(m.next>=0){m.togglePause();render();}
            else if(validRoute()){editing=false;m.play();atlas.center();render();}
            else toast(this,getString(R.string.toast_need_two_different));
        });
        hud.routeImport.setOnClickListener(v->choose(false));
        hud.routeExport.setOnClickListener(v->{
            if(m.route.size()<2) toast(this,getString(R.string.toast_need_two_points));
            else choose(true);
        });
    }
    @Override public boolean onKeyUp(int key,KeyEvent e){
        if(key==KeyEvent.KEYCODE_MENU || key==KeyEvent.KEYCODE_F1){menu();return true;}
        if(key==KeyEvent.KEYCODE_PLUS || key==KeyEvent.KEYCODE_EQUALS){atlas.zoomBy(1);return true;}
        if(key==KeyEvent.KEYCODE_MINUS){atlas.zoomBy(-1);return true;}
        if(key==KeyEvent.KEYCODE_MOVE_HOME){atlas.center();return true;}
        return super.onKeyUp(key,e);
    }
    @SuppressWarnings("deprecation")
    private void applySystemBars(MapStyle style){
        Window win=getWindow();
        boolean dark=style.dark;
        if(Build.VERSION.SDK_INT<35){
            win.setStatusBarColor(dark?0x440d1117:0x24ffffff);
            win.setNavigationBarColor(dark?0x440d1117:(Build.VERSION.SDK_INT>=27?0x24ffffff:0x66000000));
        }
        if(Build.VERSION.SDK_INT>=30){
            win.setDecorFitsSystemWindows(false);
            WindowInsetsController controller=win.getDecorView().getWindowInsetsController();
            int flags=WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS|WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
            if(controller!=null)controller.setSystemBarsAppearance(dark?0:flags,flags);
        }else{
            int vis=View.SYSTEM_UI_FLAG_LAYOUT_STABLE|View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN|View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION;
            if(!dark){
                vis|=View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
                if(Build.VERSION.SDK_INT>=27)vis|=View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            }
            win.getDecorView().setSystemUiVisibility(vis);
        }
    }
    private AlertDialog.Builder dialogBuilder(){
        return new AlertDialog.Builder(this,SettingsUi.dialogThemeRes(atlas.style()));
    }
    private AlertDialog showDialog(AlertDialog.Builder builder){
        return SettingsUi.showStyled(builder.create(),atlas.style());
    }
    private void appearance(){
        MapStyle current=atlas.style();
        MapStyle[] choices=MapStyle.values();
        ArrayAdapter<String> rows=SettingsUi.themeAdapter(this,current,choices);
        showDialog(dialogBuilder()
                .setCustomTitle(SettingsUi.header(this,current,getString(R.string.menu_appearance),getString(R.string.menu_appearance_sub,choices.length),false))
                .setSingleChoiceItems(rows,current.ordinal(),(d,index)->{
                    d.dismiss();
                    MapStyle style=choices[index];
                    if(style==atlas.style())return;
                    style.save(State.prefs);
                    atlas.setStyle(style);
                    hud.setStyle(style);
                    applySystemBars(style);
                }).setNegativeButton(R.string.btn_cancel,null));
    }
    private void chooseLanguage(){
        MapStyle style=atlas.style();
        AppLocale current=AppLocale.read(State.prefs);
        AppLocale[] choices=AppLocale.values();
        SettingsUi.Choice[] items=new SettingsUi.Choice[choices.length];
        for(int i=0;i<choices.length;i++){
            items[i]=new SettingsUi.Choice(choices[i].label(this),null);
        }
        showDialog(dialogBuilder()
                .setCustomTitle(SettingsUi.header(this,style,getString(R.string.menu_language),getString(R.string.menu_language_sub),false))
                .setSingleChoiceItems(SettingsUi.choiceAdapter(this,style,items,current.ordinal()),current.ordinal(),(d,index)->{
                    d.dismiss();
                    AppLocale next=choices[index];
                    if(next==current)return;
                    next.save(State.prefs);
                    recreate();
                }).setNegativeButton(R.string.btn_cancel,null));
    }
    private void chooseMethod(){
        MapStyle style=atlas.style();
        Output.Method[] methods=Output.Method.values();
        SettingsUi.Choice[] items={
                new SettingsUi.Choice("Smali",getString(R.string.method_smali_sub)),
                new SettingsUi.Choice("LSPosed",getString(R.string.method_lsposed_sub,State.target))
        };
        showDialog(dialogBuilder()
                .setCustomTitle(SettingsUi.header(this,style,getString(R.string.method_title),getString(R.string.method_subtitle),false))
                .setSingleChoiceItems(SettingsUi.choiceAdapter(this,style,items,State.method.ordinal()),State.method.ordinal(),(dialog,index)->{
                    dialog.dismiss();
                    Output.Method next=methods[index];
                    if(next==State.method)return;
                    if(starting||!State.setMethod(next)){
                        toast(this,getString(R.string.method_stop_first));
                        return;
                    }
                    if(next==Output.Method.LSPOSED){
                        showDialog(dialogBuilder()
                                .setCustomTitle(SettingsUi.header(this,atlas.style(),"LSPosed",getString(R.string.method_lsposed_sub_title),false))
                                .setMessage(getString(R.string.method_lsposed_guide,State.target))
                                .setPositiveButton(R.string.btn_done,null)
                                .setNeutralButton(R.string.menu_target_app,(d,i)->target()));
                    }else toast(this,getString(R.string.method_smali_toast));
                }).setNegativeButton(R.string.btn_cancel,null));
    }
    private void menu(){
        MapStyle style=atlas.style();
        String mode=getString(m.routeMode?R.string.mode_route:R.string.mode_point);
        String status=State.running?getString(R.string.status_sending,State.method.label)
                :(m.next>=0?getString(R.string.status_preview):getString(R.string.status_idle));
        String subtitle=mode+(m.routeMode?" · "+getString(R.string.points_short,m.route.size()):"")+" · "+status;
        ArrayList<SettingsUi.Row> rows=new ArrayList<>();
        rows.add(new SettingsUi.Row(getString(R.string.menu_method),State.scoped()?State.target:getString(R.string.menu_method_hint_smali),State.method.label,SettingsUi.Icon.METHOD,this::chooseMethod));
        rows.add(new SettingsUi.Row(getString(R.string.menu_appearance),style.subtitle(this),style.label,SettingsUi.Icon.THEME,this::appearance));
        rows.add(new SettingsUi.Row(getString(R.string.menu_language),getString(R.string.menu_language_sub),AppLocale.read(State.prefs).label(this),SettingsUi.Icon.LANGUAGE,this::chooseLanguage));
        rows.add(new SettingsUi.Row(getString(R.string.menu_interval),getString(R.string.menu_interval_hint),getString(R.string.interval_unit,State.intervalMs),SettingsUi.Icon.INTERVAL,this::intervals));
        rows.add(new SettingsUi.Row(
                getString(m.routeMode?R.string.menu_to_point:R.string.menu_to_route),
                getString(m.routeMode?R.string.menu_to_point_hint:R.string.menu_to_route_hint),
                m.routeMode?null:(m.route.isEmpty()?null:getString(R.string.points_short,m.route.size())),
                m.routeMode?SettingsUi.Icon.POINT:SettingsUi.Icon.ROUTE,
                ()->switchMode(!m.routeMode)));
        if(m.routeMode){
            rows.add(new SettingsUi.Row(getString(editing?R.string.menu_done:R.string.menu_add_points),
                    getString(editing?R.string.menu_done_hint:R.string.menu_add_points_hint),null,
                    editing?SettingsUi.Icon.CHECK:SettingsUi.Icon.ADD,()->{
                if(editing){editing=false;State.save();}else editRoute();
            }));
            if(editing && !m.route.isEmpty())
                rows.add(new SettingsUi.Row(getString(R.string.menu_undo_point),null,null,SettingsUi.Icon.UNDO,this::undo));
            rows.add(new SettingsUi.Row(getString(R.string.menu_speed),getString(R.string.menu_speed_hint),getString(R.string.speed_unit,speed(m.speeds[m.speedIndex])),SettingsUi.Icon.SPEED,this::speeds));
            if(m.next>=0)
                rows.add(new SettingsUi.Row(getString(m.paused?R.string.menu_resume:R.string.menu_pause),null,null,
                        m.paused?SettingsUi.Icon.PLAY:SettingsUi.Icon.PAUSE,()->{m.togglePause();render();}));
            else if(validRoute())
                rows.add(new SettingsUi.Row(getString(State.running?R.string.menu_restart_route:R.string.menu_preview),null,null,SettingsUi.Icon.PLAY,()->{
                    editing=false;m.play();atlas.center();render();
                }));
            rows.add(new SettingsUi.Row(getString(R.string.menu_options_gpx),getString(R.string.menu_options_gpx_hint),null,SettingsUi.Icon.OPTIONS,this::routes));
        }
        rows.add(new SettingsUi.Row(getString(editing?R.string.menu_enter_point:R.string.menu_enter_coords),null,null,SettingsUi.Icon.COORDS,this::enter));
        rows.add(new SettingsUi.Row(getString(R.string.menu_favorites),null,m.favorites.isEmpty()?null:String.valueOf(m.favorites.size()),SettingsUi.Icon.FAVORITE,this::favorite));
        rows.add(new SettingsUi.Row(getString(R.string.menu_center),null,null,SettingsUi.Icon.CENTER,atlas::center));
        rows.add(new SettingsUi.Row(getString(R.string.menu_zoom),null,null,SettingsUi.Icon.ZOOM,()->{
            SettingsUi.Choice[] z={
                    new SettingsUi.Choice(getString(R.string.zoom_in),getString(R.string.zoom_in_hint)),
                    new SettingsUi.Choice(getString(R.string.zoom_out),getString(R.string.zoom_out_hint))
            };
            showDialog(dialogBuilder()
                    .setCustomTitle(SettingsUi.header(this,atlas.style(),getString(R.string.menu_zoom),null,false))
                    .setAdapter(SettingsUi.choiceAdapter(this,atlas.style(),z,-1),(d,i)->atlas.zoomBy(i==0?1:-1))
                    .setNegativeButton(R.string.btn_close,null));
        }));
        if(State.scoped())
            rows.add(new SettingsUi.Row(getString(R.string.menu_target_app),getString(R.string.menu_target_app_hint),null,SettingsUi.Icon.APP,this::target));
        else
            rows.add(new SettingsUi.Row(getString(R.string.menu_check_gps),getString(R.string.menu_check_gps_hint),null,SettingsUi.Icon.CHECK,this::settings));
        rows.add(new SettingsUi.Row(getString(R.string.menu_help),null,null,SettingsUi.Icon.HELP,this::help));
        rows.add(new SettingsUi.Row(getString(R.string.menu_star_title),getString(R.string.menu_star_hint),"★ GitHub",SettingsUi.Icon.STAR,
                ()->open(new Intent(Intent.ACTION_VIEW,Uri.parse("https://github.com/seroxiko/Hop")))));

        showDialog(dialogBuilder()
                .setCustomTitle(SettingsUi.header(this,style,getString(R.string.settings_title),subtitle,State.running))
                .setAdapter(SettingsUi.menuAdapter(this,style,rows),(d,i)->rows.get(i).job.run())
                .setNegativeButton(R.string.btn_close,null));
    }
    private void speeds(){
        MapStyle style=atlas.style();
        SettingsUi.Choice[] options=new SettingsUi.Choice[4];
        for(int i=0;i<3;i++)options[i]=new SettingsUi.Choice(getString(R.string.speed_unit,speed(m.speeds[i])),getString(R.string.speed_preset,i+1));
        options[3]=new SettingsUi.Choice(getString(R.string.speed_edit),getString(R.string.speed_edit_hint));
        showDialog(dialogBuilder()
                .setCustomTitle(SettingsUi.header(this,style,getString(R.string.menu_speed),null,false))
                .setSingleChoiceItems(SettingsUi.choiceAdapter(this,style,options,m.speedIndex),m.speedIndex,(d,i)->{
                    d.dismiss();
                    if(i==3)speedDialog();
                    else{m.speedIndex=i;State.save();}
                }).setNegativeButton(R.string.btn_close,null));
    }
    private void intervals(){
        MapStyle style=atlas.style();
        int[] presets={100,250,500,1000};
        int selected=4;
        SettingsUi.Choice[] options=new SettingsUi.Choice[5];
        for(int i=0;i<presets.length;i++){
            if(State.intervalMs==presets[i])selected=i;
            String sub=presets[i]==State.DEFAULT_INTERVAL_MS?getString(R.string.interval_default):null;
            options[i]=new SettingsUi.Choice(getString(R.string.interval_unit,presets[i]),sub);
        }
        options[4]=new SettingsUi.Choice(getString(R.string.interval_custom),getString(R.string.interval_custom_hint,State.MIN_INTERVAL_MS,State.MAX_INTERVAL_MS));
        showDialog(dialogBuilder()
                .setCustomTitle(SettingsUi.header(this,style,getString(R.string.menu_interval),getString(R.string.menu_interval_hint),false))
                .setSingleChoiceItems(SettingsUi.choiceAdapter(this,style,options,selected),selected,(d,i)->{
                    d.dismiss();
                    if(i==4)intervalDialog();
                    else{State.intervalMs=presets[i];State.save();}
                }).setNegativeButton(R.string.btn_close,null));
    }
    private void intervalDialog(){
        LinearLayout box=form();
        EditText field=field(box,getString(R.string.interval_field_hint),String.valueOf(State.intervalMs),true);
        field.setInputType(InputType.TYPE_CLASS_NUMBER);
        formDialog(getString(R.string.interval_dialog_title),box,()->{
            int val=Integer.parseInt(field.getText().toString().trim());
            if(val<State.MIN_INTERVAL_MS || val>State.MAX_INTERVAL_MS)
                throw new IllegalArgumentException(getString(R.string.interval_range_error,State.MIN_INTERVAL_MS,State.MAX_INTERVAL_MS));
            State.intervalMs=val;
        });
    }
    @Override public void onSaveInstanceState(Bundle b) {
        super.onSaveInstanceState(b);atlas.save(b);atlas.onSaveInstanceState(b);b.putBoolean("editing",editing);b.putBoolean("routeMode",m.routeMode);
    }
    @Override protected void onStart(){
        super.onStart();atlas.onStart();
    }
    @Override protected void onResume(){
        super.onResume();
        atlas.onResume();
        State.listener=this::render;
        render();
    }
    @Override protected void onPause(){
        atlas.save(new Bundle());
        State.prefs.edit().putFloat("mapZoom",(float)atlas.camera.zoom).apply();
        atlas.onPause();
        h.removeCallbacks(preview);previewScheduled=false;State.listener=null;State.save();
        super.onPause();
    }
    @Override protected void onStop(){
        atlas.onStop();
        super.onStop();
    }
    @Override protected void onDestroy(){
        atlas.onDestroy();
        super.onDestroy();
    }
    @Override public void onLowMemory(){
        super.onLowMemory();
        atlas.onLowMemory();
    }
    private boolean validRoute(){return m.route.size()>=2 && m.length()>.01;}
    private void switchMode(boolean toRoute){
        if(toRoute==m.routeMode || starting)return;
        Runnable change=()->{
            SimulationService service=State.service();
            if(service!=null)service.finishSession();
            m.showRoute(toRoute);
            editing=toRoute && m.route.isEmpty();
            atlas.center();State.save();
            if(editing)toast(this,getString(R.string.toast_tap_to_add));
        };
        if(State.running)confirmReplace(getString(R.string.confirm_switch_mode),change);
        else change.run();
    }
    private void render(){
        boolean run=State.running;
        if(!run && m.routeMode && m.next>=0 && !m.paused && !previewScheduled){
            previewScheduled=true;
            time=SystemClock.elapsedRealtime();
            h.postDelayed(preview,80);
        }
        if(run)starting=false;
        start.setState(run);
        hud.updateRouteBar(m.routeMode,editing,m);
        atlas.invalidate();
    }
    private void select(Motion.Point p,boolean recenter){
        if(editing){
            if(m.route.size()>=Motion.LIMIT){toast(this,getString(R.string.toast_max_points));return;}
            m.stopRoute();m.route.add(p);
            if(m.route.size()==1)m.place(p);
        } else if(!m.routeMode && State.running){
            confirmReplace(getString(R.string.confirm_move_pin),()->{
                if(m.routeMode)return;
                m.place(p);
                if(recenter)atlas.center();
                SimulationService service=State.service();
                if(service!=null)service.refreshFixed();
                State.save();
            });
            return;
        } else { m.place(p); if(recenter)atlas.center(); }
        State.save();
    }
    private void toggle(){
        SimulationService service=State.service();
        if(service!=null){service.finishSession();return;}
        if(starting)return;
        if(m.routeMode && !validRoute()){
            toast(this,getString(R.string.toast_need_two_different));
            editRoute();return;
        }
        if(Build.VERSION.SDK_INT>=33 && checkSelfPermission("android.permission.POST_NOTIFICATIONS")!=PackageManager.PERMISSION_GRANTED
            && !State.prefs.getBoolean("asked",false)){
            State.prefs.edit().putBoolean("asked",true).apply();
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"},41);return;
        }
        startGps();
    }
    @Override public void onRequestPermissionsResult(int code,String[] p,int[] results){
        super.onRequestPermissionsResult(code,p,results);
        if(code==41)startGps();
    }
    private void startGps(){
        editing=false;starting=true;
        if(m.routeMode)atlas.center();
        State.save();
        try{ startForegroundService(new Intent(this,SimulationService.class)); }
        catch(RuntimeException e){ toast(this,getString(R.string.toast_service_failed,e.getMessage()==null?"":e.getMessage())); }
        h.postDelayed(()->starting=false,1500);
    }
    private void settings(){
        String message;
        if(State.running){
            message=getString(R.string.check_gps_running);
        }else{
            try {
                SystemOutput.checkAccess(this);
                message=getString(R.string.check_gps_ok);
            }catch(RuntimeException e){
                message=(e.getMessage()==null?getString(R.string.check_gps_unavailable):e.getMessage())+" "+getString(R.string.check_gps_unchanged);
            }
        }
        showDialog(dialogBuilder()
            .setCustomTitle(SettingsUi.header(this,atlas.style(),getString(R.string.check_gps_title),null,false))
            .setMessage(message)
            .setPositiveButton(R.string.btn_ok_got_it,null));
    }
    private void help(){
        String s=State.scoped()?getString(R.string.help_lsposed,State.target):getString(R.string.help_smali);
        showDialog(dialogBuilder()
            .setCustomTitle(SettingsUi.header(this,atlas.style(),getString(R.string.help_title),null,false))
            .setMessage(s+getString(R.string.help_common))
            .setPositiveButton(R.string.btn_ok_got_it,null));
    }
    private void open(Intent intent){try{startActivity(intent);}catch(ActivityNotFoundException e){toast(this,getString(R.string.toast_open_manually));}}
    private interface Accept {void run();}
    private LinearLayout form(){LinearLayout box=box(this,true);int p=dp(this,22);box.setPadding(p,dp(this,6),p,0);return box;}
    private EditText field(LinearLayout box,String hint,String value,boolean numeric){
        MapStyle style=atlas.style();
        EditText t=new EditText(this);t.setSingleLine(true);t.setHint(hint);t.setContentDescription(hint);
        t.setTextColor(style.ink);t.setHintTextColor(style.muted);
        if(numeric)t.setInputType(InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL|InputType.TYPE_NUMBER_FLAG_SIGNED);
        else t.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        t.setText(value);t.setSelectAllOnFocus(true);add(box,t,FULL,54,0,0,5);return t;
    }
    private void formDialog(String name,LinearLayout form,Accept ok){
        ScrollView scroll=new ScrollView(this);
        scroll.addView(form);
        AlertDialog d=showDialog(dialogBuilder()
            .setCustomTitle(SettingsUi.header(this,atlas.style(),name,null,false))
            .setView(scroll).setPositiveButton(R.string.btn_apply,null)
            .setNegativeButton(R.string.btn_cancel,null));
        d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            try{ok.run();d.dismiss();State.save();}catch(NumberFormatException e){toast(this,getString(R.string.toast_enter_number));}
            catch(IllegalArgumentException e){toast(this,e.getMessage());}
        });
    }
    private double read(EditText t){return Double.parseDouble(t.getText().toString().trim().replace(',','.'));}
    private void enter(){
        int muted=atlas.style().muted;
        LinearLayout box=form();add(box,label(this,getString(R.string.lat_label),13,muted,false),FULL,WRAP,0,0,12);
        EditText a=field(box,getString(R.string.lat_hint),String.format(Locale.US,"%.6f",m.pos.lat),true);
        add(box,label(this,getString(R.string.lon_label),13,muted,false),FULL,WRAP,0,0,8);
        EditText b=field(box,getString(R.string.lon_hint),String.format(Locale.US,"%.6f",m.pos.lon),true);
        formDialog(getString(editing?R.string.coords_add_title:R.string.coords_title),box,()->{
            double lat=read(a), lon=read(b);
            if(!(Math.abs(lat)<=90 && Math.abs(lon)<=180)) throw new IllegalArgumentException(getString(R.string.coords_range_error));
            Motion.Point pt=new Motion.Point(lat,lon);select(pt,true);if(editing)atlas.focus(pt);
        });
    }
    private void target(){
        if(State.running){toast(this,getString(R.string.toast_stop_first));return;}
        LinearLayout box=form();
        add(box,label(this,getString(R.string.target_app_desc),14,atlas.style().muted,false),FULL,WRAP,0,0,12);
        EditText pkg=field(box,getString(R.string.target_app_hint),State.target,false);
        formDialog(getString(R.string.menu_target_app),box,()->{
            String id=pkg.getText().toString().trim();
            if(!id.matches("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+"))throw new IllegalArgumentException(getString(R.string.target_invalid_pkg));
            State.target=id;
        });
    }
    private void speedDialog(){
        LinearLayout box=form();EditText[] fields=new EditText[3];
        for(int i=0;i<3;i++)fields[i]=field(box,getString(R.string.speed_field_hint,i+1),speed(m.speeds[i]),true);
        formDialog(getString(R.string.speed_dialog_title),box,()->{
            double[] values=new double[3];
            for(int i=0;i<3;i++){
                double v=read(fields[i]);if(!(v>=.1 && v<=300))throw new IllegalArgumentException(getString(R.string.speed_range_error));
                values[i]=Math.round(v*10)/10d;
            }
            System.arraycopy(values,0,m.speeds,0,3);
        });
    }
    private int favoriteIndex(){
        for(int i=0;i<m.favorites.size();i++)if(m.pos.distance(m.favorites.get(i))<.5)return i;
        return -1;
    }
    private void favorite(){
        MapStyle style=atlas.style();
        int index=favoriteIndex();
        ArrayList<SettingsUi.Choice> items=new ArrayList<>();
        items.add(new SettingsUi.Choice(getString(index<0?R.string.fav_save:R.string.fav_remove),
                getString(index<0?R.string.fav_save_hint:R.string.fav_remove_hint)));
        String savedHint=getString(R.string.fav_saved_hint);
        for(Motion.Point p:m.favorites)items.add(new SettingsUi.Choice(p.label(),savedHint));
        showDialog(dialogBuilder()
                .setCustomTitle(SettingsUi.header(this,style,getString(R.string.menu_favorites),
                        m.favorites.isEmpty()?getString(R.string.fav_empty):getString(R.string.fav_count,m.favorites.size()),false))
                .setAdapter(SettingsUi.choiceAdapter(this,style,items.toArray(new SettingsUi.Choice[0]),-1),(d,i)->{
                    if(i==0){if(index>=0)m.favorites.remove(index);else if(m.favorites.size()<Motion.LIMIT)m.favorites.add(m.pos);State.save();}
                    else select(m.favorites.get(i-1),true);
                }).setNegativeButton(R.string.btn_close,null));
    }
    private void editRoute(){
        m.stopRoute();editing=true;render();toast(this,getString(R.string.toast_tap_to_add_manual));
    }
    private void undo(){if(!m.route.isEmpty())m.route.remove(m.route.size()-1);State.save();}
    private void routes(){
        MapStyle style=atlas.style();
        double len=m.length();
        String total=len<1000?getString(R.string.dist_m,Math.round(len)):getString(R.string.dist_km,len/1000.0);
        SettingsUi.Choice[] actions={
            new SettingsUi.Choice(getString(editing?R.string.menu_done:R.string.menu_add_points),null),
            new SettingsUi.Choice(getString(R.string.route_add_current),null),
            new SettingsUi.Choice(getString(R.string.menu_restart_route),null),
            new SettingsUi.Choice(getString(R.string.route_stop),null),
            new SettingsUi.Choice((m.loop?"✓  ":"")+getString(R.string.route_loop),getString(m.loop?R.string.route_loop_on:R.string.route_loop_off)),
            new SettingsUi.Choice(getString(R.string.route_reverse),null),
            new SettingsUi.Choice(getString(R.string.menu_undo_point),null),
            new SettingsUi.Choice(getString(R.string.route_import_gpx),null),
            new SettingsUi.Choice(getString(R.string.route_export_gpx),null),
            new SettingsUi.Choice(getString(R.string.route_clear),null)
        };
        showDialog(dialogBuilder()
                .setCustomTitle(SettingsUi.header(this,style,getString(R.string.menu_options_gpx),getString(R.string.route_length_sub,total,m.route.size()),false))
                .setAdapter(SettingsUi.choiceAdapter(this,style,actions,-1),(d,i)->{
                    switch(i){
                        case 0: if(editing)editing=false;else editRoute();break;
                        case 1: m.stopRoute();if(m.route.size()<Motion.LIMIT)m.route.add(m.pos);editing=true;break;
                        case 2: if(m.route.size()<2 || m.length()<.01){toast(this,getString(R.string.toast_need_two_different_short));return;}
                            editing=false;m.play();atlas.center();break;
                        case 3: m.stopRoute();break;
                        case 4: m.loop=!m.loop;break;
                        case 5: m.stopRoute();Collections.reverse(m.route);break;
                        case 6: m.stopRoute();undo();break;
                        case 7: choose(false);break;
                        case 8: if(m.route.size()<2){toast(this,getString(R.string.toast_need_two_points));return;}choose(true);break;
                        case 9: confirmReplace(getString(R.string.route_clear_confirm),()->{m.stopRoute();m.route.clear();editing=false;State.save();});break;
                    }
                    State.save();
                }).setNegativeButton(R.string.btn_close,null));
    }
    private void confirmReplace(String title,Runnable run){
        showDialog(dialogBuilder()
                .setCustomTitle(SettingsUi.header(this,atlas.style(),title,null,false))
                .setPositiveButton(R.string.btn_yes,(d,i)->run.run()).setNegativeButton(R.string.btn_cancel,null));
    }
    private void choose(boolean export){
        Intent i=new Intent(export?Intent.ACTION_CREATE_DOCUMENT:Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);i.setType(export?"application/gpx+xml":"*/*");
        if(export)i.putExtra(Intent.EXTRA_TITLE,"Hop.gpx");
        try{startActivityForResult(i,export?EXPORT:IMPORT);}
        catch(ActivityNotFoundException e){toast(this,getString(R.string.toast_no_file_manager));}
    }
    @Override public void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(result!=RESULT_OK || data==null || data.getData()==null || (request!=IMPORT && request!=EXPORT))return;
        Uri uri=data.getData();
        if(!"content".equals(uri.getScheme()))return;
        ArrayList<Motion.Point> backup=new ArrayList<>(m.route);
        new Thread(()->{
            try{
                if(request==EXPORT){
                    Gpx.write(getContentResolver().openOutputStream(uri,"wt"),backup);
                    runOnUiThread(()->toast(this,getString(R.string.toast_route_saved)));return;
                }
                List<Motion.Point> points=Gpx.read(getContentResolver().openInputStream(uri));
                runOnUiThread(()->{
                    if(isFinishing()||isDestroyed()||!m.routeMode)return;
                    Runnable replace=()->{
                        m.stopRoute();m.route.clear();m.route.addAll(points);m.place(points.get(0));editing=false;
                        atlas.focus(points.get(0));State.save();toast(this,getString(R.string.toast_loaded_points,points.size()));
                    };
                    if(!m.route.isEmpty())confirmReplace(getString(R.string.confirm_replace_route),replace);else replace.run();
                });
            }catch(Exception e){runOnUiThread(()->toast(this,getString(R.string.toast_gpx_error)));}
        },"gpx-io").start();
    }
}
