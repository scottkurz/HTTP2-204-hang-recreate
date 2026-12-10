package repro;

import java.io.IOException;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Minimal reproducer for an HTTP/2 client hang after a 204 response to DELETE.
 *
 * Each variant is selected by the last path segment of the URL:
 *
 *   DELETE /http2-204-repro/r/plain
 *       setStatus(204) and return.  Control case: expected NOT to hang.
 *
 *   DELETE /http2-204-repro/r/flush
 *       setStatus(204); flushBuffer(); and return.
 *       Commits the response before the servlet returns.
 *
 *   DELETE /http2-204-repro/r/flush-stream
 *       setStatus(204); flushBuffer(); getOutputStream(); flushBuffer(); and return.
 *       Same call order as TsoServletProxy.doService(), but writes no bytes.
 *
 * Test each with a client that sends no Accept-Encoding header, for example:
 *   curl -v --http2 -X DELETE https://host:port/http2-204-repro/r/flush
 */
public class Http204ReproServlet extends HttpServlet {

	private static final long serialVersionUID = 1L;

	@Override
	protected void doDelete(HttpServletRequest request, HttpServletResponse response)
			throws ServletException, IOException {

		String path = request.getPathInfo();
		String variant = (path == null) ? "" : path.substring(path.lastIndexOf('/') + 1);

		switch (variant) {
		case "plain":
			response.setStatus(HttpServletResponse.SC_NO_CONTENT);
			break;

		case "flush":
			response.setStatus(HttpServletResponse.SC_NO_CONTENT);
			response.flushBuffer();
			break;

		case "flush-stream":
			response.setStatus(HttpServletResponse.SC_NO_CONTENT);
			response.flushBuffer();
			response.getOutputStream();
			response.flushBuffer();
			break;

		default:
			response.sendError(HttpServletResponse.SC_NOT_FOUND);
			break;
		}
	}
}
