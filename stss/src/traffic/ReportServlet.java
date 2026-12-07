package traffic;

import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.IOException;

/** MVC: this Servlet is the CONTROLLER, Dao is the MODEL, report.jsp is the VIEW (RequestDispatcher.forward). */
public class ReportServlet extends HttpServlet {
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        Dao dao = (Dao) getServletContext().getAttribute("dao");
        try {
            req.setAttribute("rows", dao.list());
            Engine e = (Engine) getServletContext().getAttribute("engine");
            req.setAttribute("bean", new ReportBean(e.sim));
        } catch (Exception ex) { req.setAttribute("error", ex.toString()); }
        req.getRequestDispatcher("/report.jsp").forward(req, resp);
    }
}
