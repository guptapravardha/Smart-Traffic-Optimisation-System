package traffic;

import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.IOException;
import java.util.concurrent.atomic.AtomicLong;

/** J2EE Filter: sees every request before the servlet. Counts requests and remembers the last few. */
public class LogFilter implements Filter {
    private ServletContext ctx;
    public void init(FilterConfig c) { ctx = c.getServletContext(); }
    @SuppressWarnings("unchecked")
    public void doFilter(ServletRequest req, ServletResponse res, FilterChain chain) throws IOException, ServletException {
        HttpServletRequest r = (HttpServletRequest) req;
        ((AtomicLong) ctx.getAttribute("requests")).incrementAndGet();
        String p = r.getMethod() + " " + r.getRequestURI();
        if (!p.contains("/api/state") && !p.contains(".js") && !p.contains(".css")) {
            java.util.concurrent.ConcurrentLinkedDeque<String> q = (java.util.concurrent.ConcurrentLinkedDeque<String>) ctx.getAttribute("recent");
            q.addFirst(new java.text.SimpleDateFormat("HH:mm:ss").format(new java.util.Date()) + "  " + p); while (q.size() > 12) q.removeLast();
        }
        chain.doFilter(req, res);
    }
}
