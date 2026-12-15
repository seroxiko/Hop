package dev.hop.gps;

import org.junit.Test;
import static org.junit.Assert.*;

public class MapCameraTest {
    private static MapCamera camera(double latitude,double longitude){
        MapCamera c=new MapCamera(2);c.width=720;c.height=1552;
        c.center(new Motion.Point(latitude,longitude));return c;
    }
    @Test public void roundTripAtSubpixelZoom(){
        MapCamera c=camera(55.751244,37.618423);
        c.zoom=16.78;
        Motion.Point p=c.geo(110.5,448.25);
        assertEquals(110.5,c.px(p),.001);assertEquals(448.25,c.py(p),.001);
    }
    @Test public void simultaneousPanAndZoomKeepsFingerAnchor(){
        MapCamera c=camera(55.75,37.61);
        Motion.Point anchor=c.geo(241,593);
        c.move(241,593,377,765,1.3);
        assertEquals(377,c.px(anchor),.001);assertEquals(765,c.py(anchor),.001);
        assertEquals(16+Math.log(1.3)/Math.log(2),c.zoom,1e-8);
        c.move(377,765,241,593,1/1.3);
        assertEquals(16,c.zoom,1e-8);
        assertEquals(241,c.px(anchor),.001);assertEquals(593,c.py(anchor),.001);
    }
    @Test public void panAcrossAntimeridian(){
        MapCamera c=camera(0,179.99999);Motion.Point anchor=c.geo(360,776);
        c.move(360,776,120,775,1);
        assertTrue(c.geo(360,776).lon<0);
        assertEquals(120,c.px(anchor),.001);
    }
    @Test public void clampsDoNotShiftAnchor(){
        MapCamera c=camera(-10,120);Motion.Point anchor=c.geo(222,444);
        c.move(222,444,222,444,1e5);assertEquals(19,c.zoom,0);
        assertEquals(444,c.py(anchor),.001);assertEquals(222,c.px(anchor),.001);
        c.move(222,444,222,444,1e-10);assertEquals(2,c.zoom,0);
        assertEquals(444,c.py(anchor),.001);assertEquals(222,c.px(anchor),.001);
    }
    @Test public void polesRemainFinite(){
        MapCamera c=camera(90,180);
        c.move(0,0,500,1000,1.02);
        assertTrue(Double.isFinite(c.metersPerPixel()));
        assertEquals(MapCamera.MAX_LAT,c.geo(360,776).lat,1e-8);
    }
    @Test public void previewConstrainedToRealBoundsAcrossWrapAndResize(){
        MapCamera c=camera(53,179.999);c.zoom=14;
        c.width=1272;c.height=2800;
        double world=c.world(),left=c.x-155/world,right=c.x+155/world;
        double top=c.y-321/world,bottom=c.y+321/world;
        c.x=MapCamera.wrap(c.x+220/world);
        MapCamera p=c.inside(left,top,right,bottom);
        assertNotSame(c,p);assertEquals(14,c.zoom,0);
        assertTrue(p.zoom>16);
        assertSame(p,p.inside(left,top,right,bottom));
        Motion.Point q=p.geo(30,2577);
        assertEquals(30,p.px(q),.0001);assertEquals(2577,p.py(q),.0001);
        c.width=2800;c.height=1272;
        MapCamera rotated=c.inside(left,top,right,bottom);
        assertSame(rotated,rotated.inside(left,top,right,bottom));
    }
}
