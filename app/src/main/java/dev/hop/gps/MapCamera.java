package dev.hop.gps;

/** Web Mercator camera. The two fingers share a geographic anchor at their midpoint. */
final class MapCamera {
    static final double MAX_LAT=85.0511287798066;
    final float density;
    double x,y,zoom=16;
    int width,height;
    int coveredTop,coveredBottom;
    double cy(){
        double middle=height*.5;
        if(height-coveredBottom-middle>=50*density)return middle;
        return Math.max(0,(height+coveredTop-coveredBottom)*.5);
    }
    MapCamera(float density){ this.density=density; }
    static double wrap(double v){return v-Math.floor(v);}
    static double clip(double v){return Math.min(1,Math.max(0,v));}
    static double mx(double lon){return (lon+180)/360;}
    static double my(double lat){
        double rad=Math.toRadians(Math.max(-MAX_LAT,Math.min(MAX_LAT,lat)));
        return clip((1-Math.log(Math.tan(Math.PI/4+rad/2))/Math.PI)/2);
    }
    static double lat(double y){return Math.toDegrees(Math.atan(Math.sinh(Math.PI*(1-2*y))));}
    double world(){return 256d*density*Math.pow(2,zoom);}
    float px(Motion.Point point){return (float)(width*.5+(wrap(mx(point.lon)-x+.5)-.5)*world());}
    float py(Motion.Point point){return (float)(cy()+(my(point.lat)-y)*world());}
    Motion.Point geo(double sx,double sy){
        double u=wrap(x+(sx-width*.5)/world()),v=clip(y+(sy-cy())/world());
        return new Motion.Point(lat(v),u*360-180);
    }
    void center(Motion.Point point){ x=wrap(mx(point.lon));y=my(point.lat); }
    void move(double oldX,double oldY,double newX,double newY,double factor){
        double size=world();
        double anchorX=x+(oldX-width*.5)/size;
        double anchorY=y+(oldY-cy())/size;
        if(factor>0 && Double.isFinite(factor))
            zoom=Math.min(19,Math.max(2,zoom+Math.log(factor)/Math.log(2)));
        x=wrap(anchorX-(newX-width*.5)/world());
        y=clip(anchorY-(newY-cy())/world());
    }
    // Keep an old raster readable without changing the pending zoom or its center.
    MapCamera limitPreview(double maximum){
        if(zoom<=maximum)return this;
        MapCamera shown=new MapCamera(density);
        shown.width=width;shown.height=height;
        shown.coveredTop=coveredTop;shown.coveredBottom=coveredBottom;
        shown.x=x;shown.y=y;shown.zoom=maximum;
        return shown;
    }
    // The requested camera is never limited by an old frame. If that frame cannot
    // fill the view, derive a temporary, geographically correct camera for drawing
    // and hit testing until the requested area becomes available.
    MapCamera inside(double left,double top,double right,double bottom){
        if(right<=left || bottom<=top || width<=0 || height<=0)return this;
        double requested=world();
        double world=Math.max(requested,Math.max(width/(right-left),height/(bottom-top)));
        double middleX=(left+right)*.5;
        double centerX=x+Math.rint(middleX-x);
        double centerY=y+(height*.5-cy())/requested;
        double halfX=width*.5/world,halfY=height*.5/world;
        double boundedX=Math.max(left+halfX,Math.min(right-halfX,centerX));
        double boundedY=Math.max(top+halfY,Math.min(bottom-halfY,centerY));
        if((world/requested-1)*Math.max(width,height)<.01 &&
                Math.abs(boundedX-centerX)*requested<.01 && Math.abs(boundedY-centerY)*requested<.01)return this;
        MapCamera shown=new MapCamera(density);
        shown.width=width;shown.height=height;
        shown.coveredTop=coveredTop;shown.coveredBottom=coveredBottom;
        shown.zoom=zoom+Math.log(world/requested)/Math.log(2);
        shown.x=wrap(boundedX);
        shown.y=boundedY-(height*.5-cy())/world;
        return shown;
    }
    double metersPerPixel(){return 2*Math.PI*Motion.R*Math.cos(Math.toRadians(lat(y)))/world();}
}
