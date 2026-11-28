package dev.offline.obbinstaller;
import java.io.*;import java.nio.file.*;
public final class Pavlov2483Test {
 public static void main(String[] args)throws Exception{
  Pavlov2483 ref=new Pavlov2483(Files.newInputStream(Path.of(args[0])));
  String[] names={"pakchunk0","pakchunk100","pakchunk1000","pakchunk1022","pakchunk1024","pakchunk1100","pakchunk1101","pakchunk1103"};
  Path dir=Files.createTempDirectory("transfer"); ByteArrayOutputStream data=new ByteArrayOutputStream(); DataOutputStream out=new DataOutputStream(data);out.writeInt(8);
  for(String n:names){String name=n+"-Android_ASTC.pak";out.writeUTF(name);Files.writeString(dir.resolve(name),"old");}
  for(String n:names){byte[] b=("new-"+n).getBytes();out.writeInt(b.length);out.write(b);out.writeInt(0);}
  ref.repair(dir.toFile(),new DataInputStream(new ByteArrayInputStream(data.toByteArray())),new DataOutputStream(new ByteArrayOutputStream()),()->{});
  for(String n:names)if(!Files.readString(dir.resolve(n+"-Android_ASTC.pak")).equals("new-"+n))throw new AssertionError(n);
  System.out.println("PASS: all eight replacements accept different sizes and contents");
 }
}