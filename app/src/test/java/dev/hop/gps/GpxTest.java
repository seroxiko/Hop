package dev.hop.gps;

import java.io.*;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;
import static dev.hop.gps.Motion.Point;

public class GpxTest {
    private List<Point> parse(String text)throws Exception{
        return Gpx.read(new ByteArrayInputStream(text.getBytes("UTF-8")));
    }
    @Test public void roundTrip()throws Exception{
        List<Point> source=Arrays.asList(new Point(55.700001,-179.9),new Point(-30.2412,5.982359));
        ByteArrayOutputStream data=new ByteArrayOutputStream();
        Gpx.write(data,source);
        List<Point> copy=Gpx.read(new ByteArrayInputStream(data.toByteArray()));
        assertEquals(2,copy.size());
        for(int i=0;i<2;i++)assertEquals(0,copy.get(i).distance(source.get(i)),0);
    }
    @Test public void acceptsRouteAndUtf8Bom()throws Exception{
        assertEquals(2,parse("\ufeff<gpx><rte><rtept lat='1' lon='2'/><rtept lat='2' lon='3'/></rte></gpx>").size());
    }
    @Test(expected=Exception.class) public void rejectsDtd()throws Exception{
        parse("<!DOCTYPE gpx><gpx><rtept lat='1' lon='2'/><rtept lat='3' lon='4'/></gpx>");
    }
    @Test(expected=Exception.class) public void rejectsInvalidRoute()throws Exception{
        parse("<gpx><trkpt lat='1' lon='2'/><trkpt lat='181' lon='2'/></gpx>");
    }
    @Test(expected=Exception.class) public void rejectsShortRoute()throws Exception{
        parse("<gpx><trkpt lat='-12' lon='45'/></gpx>");
    }
    @Test(expected=Exception.class) public void sizeLimit()throws Exception{
        parse("<gpx>"+"<trkpt lat='1' lon='2'/>".repeat(Motion.LIMIT+1)+"</gpx>");
    }
}
