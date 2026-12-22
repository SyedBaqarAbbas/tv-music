package dev.ytmusictv.nativeapp.remote;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.KeyStore;
import javax.net.ssl.*;
import org.json.JSONObject;

/** Isolated loopback test with a temporary identity. No browser or system trust changes. */
public final class RemoteTlsTest {
    private static final String NAME="tv.test";
    private static final InetAddress LOCAL=InetAddress.getLoopbackAddress();
    private static String fetch(SSLSocketFactory factory,String name)throws Exception{
        try(Socket tcp=new Socket(LOCAL,8787);
            SSLSocket client=(SSLSocket)factory.createSocket(tcp,name,8787,true)){
            client.setSoTimeout(5000);
            SSLParameters parameters=client.getSSLParameters();
            parameters.setEndpointIdentificationAlgorithm("HTTPS");
            client.setSSLParameters(parameters);
            client.startHandshake();
            client.getOutputStream().write(("GET / HTTP/1.1\r\nHost: "+name+":8787\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
            return new String(client.getInputStream().readAllBytes(),StandardCharsets.UTF_8);
        }
    }
    public static void main(String[] args)throws Exception{
        File dir=new File(args[0]);
        Path config=dir.toPath().resolve("phone-remote.properties");
        String settings="\npassword=local-test\nclient_id=fixture\nclient_secret=fixture\n";
        Files.writeString(config,"hostname=other.test"+settings);
        try{new RemoteConfig(dir);throw new AssertionError("Wrong hostname accepted");}
        catch(IOException expected){/* Configuration must fail closed. */}
        Files.writeString(config,"hostname="+NAME+settings);
        RemoteConfig secure=new RemoteConfig(dir);
        if(!secure.supportsAccount())throw new AssertionError("Incomplete configuration");
        KeyStore keys=KeyStore.getInstance(new File(dir,"phone-remote.p12"),"local-test".toCharArray());
        KeyStore anchors=KeyStore.getInstance("PKCS12");
        anchors.load(null,null);
        anchors.setCertificateEntry("test",keys.getCertificate("test"));
        TrustManagerFactory tm=TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
        tm.init(anchors);
        SSLContext tls=SSLContext.getInstance("TLS");
        tls.init(null,tm.getTrustManagers(),null);
        LanServer.Api api=new LanServer.Api(){
            public byte[] asset(String name){return name.getBytes(StandardCharsets.UTF_8);}
            public JSONObject call(String key,JSONObject request){throw new AssertionError();}
        };
        try(LanServer server=new LanServer(LOCAL,secure.factory,secure.name,api)){
            server.start();
            if(!server.origin.equals("https://tv.test:8787"))throw new AssertionError("Expected HTTPS");
            if(!fetch(tls.getSocketFactory(),NAME).endsWith("index.html"))throw new AssertionError("Missing page");
            try{fetch(tls.getSocketFactory(),"wrong.test");throw new AssertionError("Hostname mismatch");}
            catch(SSLHandshakeException expected){/* Client hostname verification is active. */}
        }
        System.out.println("Loopback HTTPS, certificate names and invalid configuration passed");
    }
}
