package demo.patangphone;
import java.io.*;
import java.net.*;
import javax.net.ssl.*;
import java.security.*;
import java.security.cert.CertificateFactory;
import java.util.concurrent.*;
final class Link {
 private final SSLSocketFactory sockets;
 Link() throws Exception{
  KeyStore trust=KeyStore.getInstance(KeyStore.getDefaultType());trust.load(null,null);
  trust.setCertificateEntry("mac",CertificateFactory.getInstance("X.509").generateCertificate(new ByteArrayInputStream(android.util.Base64.decode(Local.CERT,0))));
  TrustManagerFactory tm=TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());tm.init(trust);
  SSLContext tls=SSLContext.getInstance("TLS");tls.init(null,tm.getTrustManagers(),null);sockets=tls.getSocketFactory();
 }
 void checkReceiver() throws Exception{
  // Check the pinned receiver without requesting projection or sending an image.
  try(SSLSocket socket=(SSLSocket)sockets.createSocket()){
   socket.connect(new InetSocketAddress(Local.HOST,18765),3500);
   socket.setSoTimeout(3500);
   socket.startHandshake();
  }
 }
 volatile HttpsURLConnection current;
 String send(byte[] frame,String id,int seq,boolean overlay) throws Exception{
  HttpsURLConnection c=(HttpsURLConnection)new URL("https://"+Local.HOST+":18765/"+id+"/"+seq+"/"+(overlay?1:0)).openConnection(Proxy.NO_PROXY);
  current=c;c.setSSLSocketFactory(sockets);c.setInstanceFollowRedirects(false);
  c.setConnectTimeout(4000);c.setReadTimeout(4000);c.setRequestMethod("POST");c.setDoOutput(true);c.setFixedLengthStreamingMode(frame.length);
  c.setRequestProperty("Content-Type","image/jpeg");
  try{
   try(OutputStream out=c.getOutputStream()){out.write(frame);}
   try(BufferedReader in=new BufferedReader(new InputStreamReader(c.getInputStream()))){return in.readLine();}
  }finally{c.disconnect();current=null;}
 }
}
