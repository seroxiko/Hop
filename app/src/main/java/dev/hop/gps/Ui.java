package dev.hop.gps;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.*;
import android.util.TypedValue;
import android.view.*;
import android.widget.*;
import java.util.Locale;

final class Ui {
    static final int BG=0xff0c161c, PANEL=0xff172832, SUB=0xff243944,
            MINT=0xff6fe4bf, TEXT=0xfff0f8f6, MUTED=0xff554b5a, RED=0xffff9a86, INK=0xff08221b;
    static int dp(Context c,float d){ return Math.round(d*c.getResources().getDisplayMetrics().density); }
    static GradientDrawable bg(Context c,int color,int r){
        GradientDrawable g=new GradientDrawable();g.setColor(color);g.setCornerRadius(dp(c,r));return g;
    }
    static void color(TextView v,int fg,int bg,int radius){
        v.setTextColor(fg);
        v.setBackground(new RippleDrawable(android.content.res.ColorStateList.valueOf(0x44ffffff),
                bg(v.getContext(),bg,radius),bg(v.getContext(),0xffffffff,radius)));
    }
    static LinearLayout box(Context c,boolean vertical){
        LinearLayout l=new LinearLayout(c);
        l.setOrientation(vertical?LinearLayout.VERTICAL:LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);return l;
    }
    static void add(LinearLayout parent,View child,int w,int h,float weight,int left,int top) {
        Context c=parent.getContext();
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(w<0?w:dp(c,w),h<0?h:dp(c,h),weight);
        lp.leftMargin=dp(c,left);lp.topMargin=dp(c,top);parent.addView(child,lp);
    }
    static TextView label(Context c,String s,int size,int fg,boolean bold){
        TextView t=new TextView(c); t.setText(s);t.setTextColor(fg);t.setTextSize(size);
        t.setGravity(Gravity.CENTER_VERTICAL); t.setIncludeFontPadding(false);
        if(bold)t.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        return t;
    }
    static TextView button(Context c,String title,View.OnClickListener onClick){
        TextView t=label(c,title,14,TEXT,true);
        t.setSingleLine(true);t.setHorizontallyScrolling(false);t.setGravity(Gravity.CENTER);t.setPadding(dp(c,5),0,dp(c,5),0);
        t.setAutoSizeTextTypeUniformWithConfiguration(10,14,1,TypedValue.COMPLEX_UNIT_SP);
        color(t,TEXT,SUB,13);t.setOnClickListener(onClick);t.setFocusable(true);
        return t;
    }
    static String speed(double n){return String.format(Locale.US,Math.round(n)==n?"%.0f":"%.1f",n);}
    static void toast(Context c,String s){Toast.makeText(c,s,Toast.LENGTH_LONG).show();}
}
