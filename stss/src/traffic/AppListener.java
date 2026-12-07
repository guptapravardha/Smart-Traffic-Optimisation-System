package traffic;

import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.util.concurrent.atomic.*;

/** J2EE listeners: starts the simulation when the web application starts, counts live HTTP sessions. */
public class AppListener implements ServletContextListener, HttpSessionListener {
    public static final AtomicInteger sessions = new AtomicInteger();
    private Engine engine;

    public void contextInitialized(ServletContextEvent e) {
        ServletContext ctx = e.getServletContext();
        engine = new Engine();
        ctx.setAttribute("engine", engine);
        ctx.setAttribute("requests", new AtomicLong());
        ctx.setAttribute("recent", new java.util.concurrent.ConcurrentLinkedDeque<String>());
        ctx.setAttribute("startedAt", new java.util.Date().toString());
        try { ctx.setAttribute("dao", new Dao(new java.io.File("data").getAbsolutePath())); }
        catch (Exception ex) { ctx.setAttribute("daoError", ex.toString()); }
        Thread th = new Thread(engine, "simulation"); th.setDaemon(true); th.start();
    }
    public void contextDestroyed(ServletContextEvent e) { engine.alive = false; }
    public void sessionCreated(HttpSessionEvent e) { sessions.incrementAndGet(); }
    public void sessionDestroyed(HttpSessionEvent e) { sessions.decrementAndGet(); }
}
