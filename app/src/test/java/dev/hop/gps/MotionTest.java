package dev.hop.gps;

import org.junit.Test;
import static org.junit.Assert.*;
import static dev.hop.gps.Motion.Point;

public class MotionTest {
    private final Motion m=new Motion();
    private final Point home=m.pos;
    private void route(){
        m.route.add(home);m.route.add(home.move(0,3));m.route.add(home.move(0,3).move(90,2));
        m.speeds[0]=3.6;m.play();
    }
    @Test public void fixedPointIsDefaultAndNeverDrifts(){
        assertFalse(m.routeMode);
        m.route.add(home);m.route.add(home.move(0,200));m.loop=true;
        for(int i=0;i<14400;i++) {
            m.speedIndex=i%3;m.tick(.25);
            assertSame(home,m.pos);assertEquals(0,m.velocity,0);assertEquals(-1,m.next);
        }
    }
    @Test public void chosenSpeedAppliesOnRouteOnly(){
        Point other=home.move(45,5000);
        m.route.add(home);m.route.add(other);m.play();
        m.speedIndex=1;m.tick(3.6);assertEquals(15,home.distance(m.pos),.0001);
        m.speedIndex=2;m.tick(3.6);assertEquals(65,home.distance(m.pos),.0001);
        m.showRoute(false);m.tick(3.6);assertSame(home,m.pos);assertEquals(0,m.velocity,0);
    }
    @Test public void eastAcrossDateLine(){
        Point a=new Point(0,179.999); Point b=a.move(90,1000);
        assertTrue(b.lon<0);assertEquals(1000,a.distance(b),.001);assertEquals(90,a.heading(b),.001);
    }
    @Test public void passesNorthPole(){
        Point a=new Point(89.999,15);Point b=a.move(0,500);
        assertTrue(b.lat<90);assertEquals(500,a.distance(b),.01);
    }
    @Test public void skipLegsAndFinish(){
        route();m.tick(4);assertEquals(2,m.next);
        assertEquals(1,m.pos.distance(m.route.get(2)),.0001);
        m.tick(2);assertEquals(-1,m.next);assertSame(m.route.get(2),m.pos);assertEquals(0,m.velocity,0);
    }
    @Test public void pauseAndResume(){
        route();m.tick(1);m.togglePause();Point last=m.pos;m.tick(12);
        assertSame(last,m.pos);m.togglePause();m.tick(1);assertEquals(2,home.distance(m.pos),.001);
    }
    @Test public void loopClosesWithoutJump(){
        route();m.loop=true;m.tick(6);assertEquals(0,m.next);
        assertEquals(1,m.pos.distance(m.route.get(2)),.001);
        assertEquals(5+Math.sqrt(13),m.length(),.001);
        m.tick(m.length()-5);assertEquals(1,m.next);assertEquals(1,m.pos.distance(home),.001);
    }
    @Test(timeout=1500) public void emptySegmentsDoNotHang(){
        m.route.add(home);m.route.add(home);m.loop=true;m.play();m.tick(5);assertEquals(-1,m.next);
    }
    @Test public void returningToPointRestoresPinAfterPauseAndEditing(){
        Point pin=new Point(51.5,179.6);m.place(pin);
        route();m.tick(2.5);m.togglePause();m.place(home);
        m.showRoute(false);m.tick(2);
        assertSame(pin,m.pos);assertFalse(m.paused);assertEquals(0,m.bearing,0);
    }
    @Test public void completingRoutePreservesPin(){
        Point pin=new Point(.001,0);m.place(pin);route();m.tick(10);
        assertSame(pin,m.fixed);assertSame(m.route.get(2),m.pos);
        m.showRoute(false);assertSame(pin,m.pos);
    }
    @Test(expected=IllegalArgumentException.class) public void invalidLatitude(){new Point(90.1,0);}
    @Test(expected=IllegalArgumentException.class) public void invalidLongitude(){new Point(88,-181);}
    @Test(expected=IllegalArgumentException.class) public void invalidNaN(){new Point(Double.NaN,0);}
}
