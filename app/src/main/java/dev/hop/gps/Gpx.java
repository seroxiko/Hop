package dev.hop.gps;

import java.io.*;
import java.util.*;
import javax.xml.parsers.SAXParserFactory;
import org.xml.sax.*;
import org.xml.sax.helpers.DefaultHandler;

final class Gpx {
    static List<Motion.Point> read(InputStream source) throws Exception {
        ArrayList<Motion.Point> points=new ArrayList<>();
        byte[] bytes;
        try(InputStream in=source; ByteArrayOutputStream data=new ByteArrayOutputStream()){
            byte[] buf=new byte[8192];
            int n;
            while((n=in.read(buf))!=-1) {
                if(data.size()+n>5*1024*1024)throw new IOException("GPX > 5 MB");
                data.write(buf,0,n);
            }
            bytes=data.toByteArray();
        }
        String text=new String(bytes,java.nio.charset.StandardCharsets.UTF_8);
        if(text.indexOf(0)>=0 || text.contains("<!DOCTYPE") || text.contains("<!ENTITY"))throw new SAXException("DTD");
        SAXParserFactory factory=SAXParserFactory.newInstance();
        factory.setNamespaceAware(true);
        XMLReader reader=factory.newSAXParser().getXMLReader();
        reader.setEntityResolver((publicId,systemId)->{throw new SAXException("External entity");});
        reader.setContentHandler(new DefaultHandler(){
            int depth;
            @Override public void startElement(String uri,String local,String name,Attributes attrs)throws SAXException {
                if(++depth>64 || (depth==1 && !"gpx".equals(local)))throw new SAXException("GPX");
                if(!"trkpt".equals(local) && !"rtept".equals(local))return;
                if(points.size()>=Motion.LIMIT)throw new SAXException("Too many points");
                points.add(new Motion.Point(Double.parseDouble(attrs.getValue("lat")),Double.parseDouble(attrs.getValue("lon"))));
            }
            @Override public void endElement(String uri,String local,String name){depth--;}
        });
        reader.parse(new InputSource(new StringReader(text.startsWith("\ufeff")?text.substring(1):text)));
        if(points.size()<2) throw new SAXException("Route too short");
        return points;
    }
    static void write(OutputStream stream,List<Motion.Point> points) throws IOException {
        try(Writer w=new BufferedWriter(new OutputStreamWriter(stream,"UTF-8"))){
            w.write("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n");
            w.write("<gpx version=\"1.1\" creator=\"Hop\" xmlns=\"http://www.topografix.com/GPX/1/1\"><trk><trkseg>\n");
            for(Motion.Point p:points)w.write("<trkpt lat=\""+p.lat+"\" lon=\""+p.lon+"\"/>\n");
            w.write("</trkseg></trk></gpx>\n");
        }
    }
}
