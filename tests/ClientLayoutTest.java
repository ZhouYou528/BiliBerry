package app.biliberry;

import java.io.*;
import java.util.Arrays;
import bbl21.me.security.SecureRandom;

/** Offline interoperability fixtures. Every input deliberately ends before
 * certificate exchange. None may establish a connection. */
public final class ClientLayoutTest {
    private static int count;
    private static final SecureRandom random=ApiTLS.entropy();

    private static byte[] hello(int suite,boolean extension)throws IOException{
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        DataOutputStream d=new DataOutputStream(bytes);
        d.writeShort(0x0303);
        d.write(new byte[32]); // test fixture only
        d.writeByte(0);
        d.writeShort(suite);
        d.writeByte(0);
        if(extension)d.write(new byte[]{0,5,(byte)255,1,0,1,0});
        return bytes.toByteArray();
    }

    private static void receive(int type,byte[] payload,String point,int alert)throws Exception{
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        DataOutputStream d=new DataOutputStream(bytes);
        d.writeByte(22);
        d.writeShort(0x0303);
        d.writeShort(4+payload.length);
        d.writeByte(type);
        d.writeByte(0);
        d.writeShort(payload.length);
        d.write(payload);
        ApiTLS client=new ApiTLS();
        ByteArrayOutputStream sent=new ByteArrayOutputStream();
        try{
            client.openProtocol(new ByteArrayInputStream(bytes.toByteArray()),sent,random).connect(client);
            throw new AssertionError("incomplete handshake accepted");
        }catch(IOException expected){
            if(!point.equals(client.at()))
                throw new AssertionError("expected "+point+" at "+client.trace(),expected);
        }
        byte[] wire=sent.toByteArray();
        int first=5+((wire[3]&255)<<8)+(wire[4]&255);
        if(!LocalChecks.hello(wire,first))throw new AssertionError("invalid client greeting");
        // The public connect() method reports IOException for all fatal alerts.
        // Inspect the local test stream to distinguish the actual alert codes.
        if(wire.length!=first+7 || wire[first]!=21 || wire[first+5]!=2 || (wire[first+6]&255)!=alert)
            throw new AssertionError("expected alert "+alert+" at "+point+" got "+(wire[wire.length-1]&255));
        // Compare the public greeting format across builds. Exclude the random
        // field, and never print actual handshake data.
        byte[] greeting=Arrays.copyOf(wire,first);
        Arrays.fill(greeting,11,43,(byte)0);
        System.out.println("fixture "+type+" / "+client.at()+" / "+alert+" / "+Arrays.hashCode(greeting));
        count++;
    }
    public static void main(String[] args)throws Exception{
        // Accepted greetings reach H2 ok and abort only upon the fixture EOF.
        receive(2,hello(0xc02f,true),"H2 ok",40);
        receive(2,hello(0xc030,true),"H2 ok",40);
        receive(2,hello(0xc02f,false),"S3 extensions",40);
        // An empty server_name acknowledgement is allowed for our SNI.
        byte[] base=hello(0xc02f,true);
        byte[] ack=Arrays.copyOf(base,base.length+4);
        ack[base.length-6]=9; // extension list length, including type 0, length 0
        receive(2,ack,"H2 ok",40);
        // Replace that type with one we never offered. The expected alert
        // is unsupported_extension, before the fixture EOF.
        ack[base.length]=0x12;
        ack[base.length+1]=0x34;
        receive(2,ack,"S3 extensions",110);
        receive(0,new byte[0],"H0 ok",40);
        // All other message kinds must be refused before ServerHello.
        for(int type:new int[]{1,3,4,11,12,13,14,15,16,22,23})
            receive(type,new byte[0],"H"+type,10);
        System.out.println("PASS / "+count+" client greeting and server message fixtures");
    }
}
