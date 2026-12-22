import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import javax.imageio.ImageIO;

class Rabbit {
    static final String header="<vector xmlns:android=\"http://schemas.android.com/apk/res/android\" android:width=\"108dp\" android:height=\"108dp\" android:viewportWidth=\"108\" android:viewportHeight=\"108\">\n";
    static final String ink="#151518", paper="#FFFFFF", vermilion="#E33B30";
    static final StringBuilder xml=new StringBuilder(header);
    static final BufferedImage image=new BufferedImage(2048,2048,BufferedImage.TYPE_INT_ARGB);
    static final Graphics2D g=image.createGraphics();
    static void mark(String path,float width) {
        var p=new Path2D.Double();
        try(var s=new Scanner(path)){
            while(s.hasNext())switch(s.next()){
                case "M" -> p.moveTo(s.nextDouble(),s.nextDouble());
                case "L" -> p.lineTo(s.nextDouble(),s.nextDouble());
                case "Q" -> p.quadTo(s.nextDouble(),s.nextDouble(),s.nextDouble(),s.nextDouble());
                case "C" -> p.curveTo(s.nextDouble(),s.nextDouble(),s.nextDouble(),s.nextDouble(),s.nextDouble(),s.nextDouble());
                case "Z" -> p.closePath();
            }
        }
        xml.append("    <path android:pathData=\"").append(path).append("\" ");
        if(width>0){
            xml.append("android:strokeLineCap=\"round\" android:strokeLineJoin=\"round\" android:strokeColor=\"").append(ink).append("\" android:strokeWidth=\"").append(width).append("\"/>\n");
            g.setColor(Color.decode(ink));g.setStroke(new BasicStroke(width,BasicStroke.CAP_ROUND,BasicStroke.JOIN_ROUND));g.draw(p);
        } else {
            xml.append("android:fillColor=\"").append(vermilion).append("\"/>\n");
            g.setColor(Color.decode(vermilion));g.fill(p);
        }
    }
    public static void main(String[] args)throws Exception{
        Locale.setDefault(Locale.ROOT);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
        g.scale(2048./72,2048./72);g.translate(-18,-18);
        g.setColor(Color.decode(paper));g.fill(new RoundRectangle2D.Double(18,18,72,72,32,32));
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL,RenderingHints.VALUE_STROKE_PURE);
        mark("M 40 44.3 C 36.3 39 35.9 32.8 40.1 32 C 44.2 31.2 46.8 36.9 48 41.6 M 54.1 40.9 C 53.6 35 55.3 29.3 59.3 29.4 C 63.7 29.5 64.1 36.1 61.4 42",2.5f);
        mark("M 31 57.6 C 30.4 48.1 38.8 42.8 49.1 41.5 C 59.3 40.2 67.6 43 69 52.2 Q 50.1 51.5 31 57.6 Z",2.5f);
        mark("M 33 57.1 C 33.1 68.3 40.1 76.2 51.5 76.2 C 57.5 76.2 62.3 74 65.2 70.6 M 67.2 52.3 Q 68.4 56.6 67.6 60.5",2.5f);
        mark("M 43.2 61.5 L 43.5 63.6 M 56.2 59.7 L 56.5 61.8",3.65f);
        mark("M 48.6 65.6 Q 50.6 68 52.1 65.1",1.85f);
        mark("M 48.7 43.9 L 50.2 46 L 52.8 46 L 51 48 L 51.8 50.5 L 49.4 49.5 L 47.2 51 L 47.4 48.4 L 45.2 46.9 L 47.8 46.3 Z",0);
        mark("M 70.85 61.4 L 72.2 52.9 C 72.9 48.3 79.7 49.3 79 54 L 77 66 C 80.7 70.1 77.7 76.5 72.3 76.5 C 69 76.5 66.4 74 66.4 70.7 Q 66.4 69 67.2 67.9",2.35f);
        mark("M 62.3 66.4 C 61.4 63.6 63.8 60.4 67 60.3 L 68.3 60.3 C 72.1 60.4 72 66.7 68.2 67.7 L 67.3 67.9 Q 65.7 68.3 65.2 70.6",2.35f);
        mark("M 74.7 55.8 C 74.9 54.4 77 54.7 76.8 56.1 L 74.5 69 C 76.1 71 74.7 73.5 72.4 73.5 C 69.4 73.5 68.9 69.4 72.5 68.3 Z",0);
        var dir=Path.of("app/src/main/res/drawable");String data=xml+"</vector>\n";
        Files.writeString(dir.resolve("eclipse.xml"),data);
        Files.writeString(dir.resolve("eclipse_mono.xml"),data.replace(ink,"#FFFFFF").replace(vermilion,"#FFFFFF"));
        Files.writeString(dir.resolve("eclipse_bg.xml"),header+"    <path android:fillColor=\""+paper+"\" android:pathData=\"M0,0H108V108H0Z\"/>\n</vector>\n");
        g.dispose();
        int size=args.length>1 ? Integer.parseInt(args[1]) : 1024;
        var out=new BufferedImage(size,size,BufferedImage.TYPE_INT_ARGB);
        var h=out.createGraphics();
        h.drawImage(image.getScaledInstance(size,size,Image.SCALE_AREA_AVERAGING),0,0,null);
        h.dispose();
        ImageIO.write(out,"png",new File(args[0]));
    }
}
