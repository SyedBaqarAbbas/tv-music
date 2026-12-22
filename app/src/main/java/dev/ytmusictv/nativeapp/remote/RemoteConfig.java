package dev.ytmusictv.nativeapp.remote;

import java.io.*;
import java.security.KeyStore;
import java.security.cert.X509Certificate;
import java.util.*;
import javax.net.ServerSocketFactory;
import javax.net.ssl.*;

/** Optional deployment settings live only in the TV's app-private directory. */
final class RemoteConfig {
    final String name,client,secret;
    final ServerSocketFactory factory;
    RemoteConfig(File dir)throws Exception {
        File settings=new File(dir,"phone-remote.properties");
        Properties p=new Properties();
        if(settings.isFile())try(FileInputStream in=new FileInputStream(settings)){p.load(in);}
        name=p.getProperty("hostname","").trim().toLowerCase(Locale.ROOT);
        client=p.getProperty("client_id","");
        secret=p.getProperty("client_secret","");
        if(!settings.isFile()){factory=ServerSocketFactory.getDefault();return;}
        if(!name.matches("[a-z0-9.-]{3,120}")||!name.contains("."))throw new IOException();
        char[] pass=p.getProperty("password","").toCharArray();
        KeyStore keys=KeyStore.getInstance("PKCS12");
        try(FileInputStream in=new FileInputStream(new File(dir,"phone-remote.p12"))){keys.load(in,pass);}
        String alias=keys.aliases().nextElement();
        if(!keys.isKeyEntry(alias))throw new IOException();
        X509Certificate leaf=(X509Certificate)keys.getCertificate(alias);
        leaf.checkValidity();
        boolean match=false;
        for(List<?> entry:leaf.getSubjectAlternativeNames())
            if(Integer.valueOf(2).equals(entry.get(0))&&name.equalsIgnoreCase(entry.get(1).toString()))match=true;
        if(!match)throw new IOException();
        KeyManagerFactory km=KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
        km.init(keys,pass);Arrays.fill(pass,'\0');
        SSLContext tls=SSLContext.getInstance("TLS");
        tls.init(km.getKeyManagers(),null,null);
        factory=tls.getServerSocketFactory();
    }
    boolean supportsAccount(){return !name.isEmpty()&&!client.isEmpty()&&!secret.isEmpty();}
}
