import net.runelite.cache.definitions.*;
import net.runelite.cache.definitions.loaders.*;
import java.nio.file.*;
import java.util.*;

/** Exports merged Olm hand objects + baked animation frames as JSON. */
public class Export {
  static String D="/home/claude/olmdata/";
  static Map<Integer,FramemapDefinition> fms=new HashMap<>();
  static FrameDefinition frame(int id) throws Exception {
    int fs=id>>>16, f=id&0xFFFF; byte[] b=Files.readAllBytes(Paths.get(D+"frames/"+fs+"_"+f));
    int fm=((b[0]&255)<<8)|(b[1]&255);
    FramemapDefinition m=fms.computeIfAbsent(fm,k->{try{return new FramemapLoader().load(k,Files.readAllBytes(Paths.get(D+"framemaps/"+k)));}catch(Exception e){throw new RuntimeException(e);}});
    return new FrameLoader().load(m,id,b);
  }
  static ModelDefinition load(int id) throws Exception { return new ModelLoader().load(id,Files.readAllBytes(Paths.get(D+"models/"+id))); }
  static int[] cat(int[] a,int[] b,int off){int[] r=new int[a.length+b.length];System.arraycopy(a,0,r,0,a.length);for(int i=0;i<b.length;i++)r[a.length+i]=b[i]+off;return r;}
  static ModelDefinition merge(ModelDefinition a, ModelDefinition b){
    ModelDefinition m=new ModelDefinition();
    m.vertexCount=a.vertexCount+b.vertexCount; m.faceCount=a.faceCount+b.faceCount;
    m.vertexX=cat(a.vertexX,b.vertexX,0); m.vertexY=cat(a.vertexY,b.vertexY,0); m.vertexZ=cat(a.vertexZ,b.vertexZ,0);
    m.faceIndices1=cat(a.faceIndices1,b.faceIndices1,a.vertexCount); m.faceIndices2=cat(a.faceIndices2,b.faceIndices2,a.vertexCount); m.faceIndices3=cat(a.faceIndices3,b.faceIndices3,a.vertexCount);
    m.faceColors=new short[m.faceCount]; System.arraycopy(a.faceColors,0,m.faceColors,0,a.faceCount); System.arraycopy(b.faceColors,0,m.faceColors,a.faceCount,b.faceCount);
    m.faceTransparencies=new byte[m.faceCount];
    if(a.faceTransparencies!=null) System.arraycopy(a.faceTransparencies,0,m.faceTransparencies,0,a.faceCount);
    if(b.faceTransparencies!=null) System.arraycopy(b.faceTransparencies,0,m.faceTransparencies,a.faceCount,b.faceCount);
    m.faceRenderTypes=new byte[m.faceCount];
    if(a.faceRenderTypes!=null) System.arraycopy(a.faceRenderTypes,0,m.faceRenderTypes,0,a.faceCount);
    if(b.faceRenderTypes!=null) System.arraycopy(b.faceRenderTypes,0,m.faceRenderTypes,a.faceCount,b.faceCount);
    int[] ga=a.packedVertexGroups!=null?a.packedVertexGroups:new int[a.vertexCount];
    int[] gb=b.packedVertexGroups!=null?b.packedVertexGroups:new int[b.vertexCount];
    m.packedVertexGroups=cat(ga,gb,0);
    m.computeAnimationTables();
    return m;
  }
  static void apply(ModelDefinition md, FrameDefinition fd){
    md.resetAnim();
    for(int i=0;i<fd.translatorCount;i++){int idx=fd.indexFrameIds[i];
      md.animate(fd.framemap.types[idx], fd.framemap.frameMaps[idx], fd.translator_x[i], fd.translator_y[i], fd.translator_z[i]);}
  }
  static String arr(int[] a){StringBuilder s=new StringBuilder("[");for(int i=0;i<a.length;i++){if(i>0)s.append(',');s.append(a[i]);}return s.append(']').toString();}
  static int[] arr(short[] a){int[] r=new int[a.length];for(int i=0;i<a.length;i++)r[i]=a[i]&0xFFFF;return r;}
  static int[] arr(byte[] a){int[] r=new int[a.length];for(int i=0;i<a.length;i++)r[i]=a[i]&0xFF;return r;}

  public static void main(String[] args) throws Exception {
    // name, claw model, surround model, sequences
    Object[][] hands={
      {"left", 32526, 32525, new int[][]{{7355},{7360},{7361},{7362},{7356},{7357},{7358},{7359},{7354},{7370}},
        new String[]{"Idle","Clench","Clenched","Unclench","Cast: crystal burst","Cast: heal","Cast: lightning","Cast: swap","Rise","Death"}},
      {"right", 32516, 32517, new int[][]{{7351},{7350},{7352}}, new String[]{"Idle","Rise","Death"}},
    };
    String meta=new String(Files.readAllBytes(Paths.get(D+"meta.json")));
    StringBuilder out=new StringBuilder("{");
    for(int h=0;h<hands.length;h++){
      Object[] H=hands[h]; ModelDefinition claw=load((int)H[1]), sur=load((int)H[2]);
      ModelDefinition m=merge(claw,sur);
      if(h>0) out.append(',');
      out.append('"').append(H[0]).append("\":{\"clawFaces\":").append(claw.faceCount)
        .append(",\"clawModel\":").append(H[1]).append(",\"surroundModel\":").append(H[2])
        .append(",\"vx\":").append(arr(m.vertexX)).append(",\"vy\":").append(arr(m.vertexY)).append(",\"vz\":").append(arr(m.vertexZ))
        .append(",\"f1\":").append(arr(m.faceIndices1)).append(",\"f2\":").append(arr(m.faceIndices2)).append(",\"f3\":").append(arr(m.faceIndices3))
        .append(",\"col\":").append(arr(arr(m.faceColors))).append(",\"alpha\":").append(arr(arr(m.faceTransparencies)))
        .append(",\"anims\":[");
      int[][] seqs=(int[][])H[3]; String[] names=(String[])H[4];
      for(int s=0;s<seqs.length;s++){
        int seq=seqs[s][0]; int i=meta.indexOf("\""+seq+"\": {"); 
        int li=meta.indexOf("\"lengths\"",i), ls=meta.indexOf("[",li), le=meta.indexOf("]",ls);
        int fi=meta.indexOf("\"frames\"",i), fs=meta.indexOf("[",fi), fe=meta.indexOf("]",fs);
        String[] lens=meta.substring(ls+1,le).replaceAll("\\s","").split(","), fids=meta.substring(fs+1,fe).replaceAll("\\s","").split(",");
        if(s>0) out.append(',');
        out.append("{\"name\":\"").append(names[s]).append("\",\"seq\":").append(seq).append(",\"lengths\":[").append(String.join(",",lens)).append("],\"frames\":[");
        for(int k=0;k<fids.length;k++){
          apply(m, frame(Integer.parseInt(fids[k])));
          if(k>0) out.append(',');
          int[] flat=new int[m.vertexCount*3]; for(int v=0;v<m.vertexCount;v++){flat[v*3]=m.vertexX[v];flat[v*3+1]=m.vertexY[v];flat[v*3+2]=m.vertexZ[v];}
          out.append(arr(flat));
        }
        m.resetAnim();
        out.append("]}");
      }
      out.append("]}");
      System.err.println(H[0]+": verts "+m.vertexCount+" faces "+m.faceCount+" claw faces "+claw.faceCount);
    }
    out.append('}');
    Files.write(Paths.get("/home/claude/olmdata/hands.json"), out.toString().getBytes());
  }
}
