package traffic;

import java.io.File;
import org.apache.catalina.Context;
import org.apache.catalina.startup.Tomcat;
import org.apache.tomcat.util.descriptor.web.FilterDef;
import org.apache.tomcat.util.descriptor.web.FilterMap;

/** Starts an embedded Apache Tomcat (the servlet/JSP container) and registers our servlets, filter and listener. */
public class Main {
    static int httpsPort = 0;

    /** Creates a self-signed certificate (keytool, part of the JDK) once and opens a second, HTTPS port. If anything fails the HTTP port still works. */
    static void enableHttps(Tomcat tomcat, int port) {
        try {
            File ks = new File("data/https.p12");
            if (!ks.exists()) {
                ks.getParentFile().mkdirs();
                Process p = new ProcessBuilder("keytool", "-genkeypair", "-alias", "traffic", "-keyalg", "RSA", "-keysize", "2048", "-validity", "825", "-storetype", "PKCS12",
                        "-keystore", ks.getPath(), "-storepass", "changeit", "-dname", "CN=localhost", "-ext", "san=dns:localhost,ip:127.0.0.1").redirectErrorStream(true).start();
                p.getInputStream().readAllBytes(); if (p.waitFor() != 0) throw new IllegalStateException("keytool failed");
            }
            org.apache.catalina.connector.Connector c = new org.apache.catalina.connector.Connector("HTTP/1.1");
            c.setPort(port); c.setScheme("https"); c.setSecure(true); c.setProperty("SSLEnabled", "true");
            org.apache.tomcat.util.net.SSLHostConfig h = new org.apache.tomcat.util.net.SSLHostConfig();
            org.apache.tomcat.util.net.SSLHostConfigCertificate cert = new org.apache.tomcat.util.net.SSLHostConfigCertificate(h, org.apache.tomcat.util.net.SSLHostConfigCertificate.Type.RSA);
            cert.setCertificateKeystoreFile(ks.getAbsolutePath()); cert.setCertificateKeystorePassword("changeit"); cert.setCertificateKeystoreType("PKCS12");
            h.addCertificate(cert); c.addSslHostConfig(h);
            tomcat.getService().addConnector(c); httpsPort = port;
        } catch (Throwable t) { System.out.println("  (HTTPS not enabled: " + t + ")"); }
    }

    public static void main(String[] args) throws Exception {
        // Port order: command-line argument (run.bat / run.sh) > PORT environment variable (Render) > 8080
        String envPort = System.getenv("PORT");
        boolean cloud = envPort != null && !envPort.isBlank();
        int port = args.length > 0 ? Integer.parseInt(args[0]) : (cloud ? Integer.parseInt(envPort.trim()) : 8080);
        Tomcat tomcat = new Tomcat();
        tomcat.setBaseDir(new File("tomcat-work").getAbsolutePath());
        tomcat.setPort(port);
        tomcat.getConnector().setProperty("address", "0.0.0.0");   // listen on all interfaces (required on Render)
        if (!cloud) enableHttps(tomcat, args.length > 1 ? Integer.parseInt(args[1]) : 8443);   // on Render the platform provides HTTPS itself   // optional HTTPS so phones can share GPS (browsers require HTTPS off-localhost)
        Context ctx = tomcat.addWebapp("", new File("webapp").getAbsolutePath());
        ctx.addApplicationListener(AppListener.class.getName());          // ServletContextListener + HttpSessionListener

        FilterDef fd = new FilterDef(); fd.setFilterName("log"); fd.setFilter(new LogFilter()); ctx.addFilterDef(fd);
        FilterMap fm = new FilterMap(); fm.setFilterName("log"); fm.addURLPattern("/*"); ctx.addFilterMap(fm);

        Tomcat.addServlet(ctx, "api", new ApiServlet());       ctx.addServletMappingDecoded("/api/*", "api");
        Tomcat.addServlet(ctx, "detect", new DetectionServlet()); ctx.addServletMappingDecoded("/api/detect/*", "detect");   // camera + GPS detection API
        Tomcat.addServlet(ctx, "report", new ReportServlet()); ctx.addServletMappingDecoded("/report", "report");

        tomcat.start();
        System.out.println();
        System.out.println("  Smart Traffic Signal System is running.");
        System.out.println("  Open in your browser:  http://localhost:" + port);
        if (httpsPort > 0) System.out.println("  HTTPS (for phones, self-signed): https://<this-computer-ip>:" + httpsPort + "/probe.html");
        System.out.println("  Press Ctrl+C in this window to stop.");
        tomcat.getServer().await();
    }
}
