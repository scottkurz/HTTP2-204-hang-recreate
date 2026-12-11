package repro;

import java.io.IOException;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Minimal reproducer for an HTTP/2 client hang after an empty response that the servlet
 * commits (flushBuffer()) before it returns.
 *
 * The variant is the last path segment of the URL.  Any HTTP method may be used (DELETE, POST,
 * GET, HEAD, ...).  The optional query parameter "status" sets the response status; the
 * default is shown for each variant.  Valid values are 200 to 599.
 *
 *   /r/plain          setStatus(status); return.
 *                     Control: nothing is committed early.  Default status 204.
 *
 *   /r/flush          setStatus(status); flushBuffer(); return.
 *                     Commits an empty response before the servlet returns.  Default 204.
 *
 *   /r/flush-stream   setStatus(status); flushBuffer(); getOutputStream(); flushBuffer(); return.
 *                     The same call order as TsoServletProxy.doService(), with no bytes written.
 *                     Default 204.
 *
 *   /r/flush-length   setStatus(status); setContentLength(0); flushBuffer(); return.
 *                     Declares an empty body, then commits.  Default 201.
 *
 *   /r/flush-close    setStatus(status); flushBuffer(); getOutputStream().close(); return.
 *                     Commits, then closes the stream.  Default 204.
 *
 *   /r/body           setStatus(status); getWriter().write("x"); flushBuffer(); return.
 *                     Control: the committed response has a body.  Default 200.
 *
 * Examples (test with a client that sends no Accept-Encoding header):
 *   curl -v --http2 --max-time 15 -X DELETE https://host:9443/r/flush
 *   curl -v --http2 --max-time 15 -X POST   https://host:9443/r/flush?status=201
 *   curl -v --http2 --max-time 15 -I        https://host:9443/r/flush      (HEAD)
 *   curl -v --http2 --max-time 15 -X DELETE https://host:9443/r/flush?status=304
 */
public class Http204ReproServlet extends HttpServlet {

	private static final long serialVersionUID = 1L;

	private static final int MIN_STATUS = 200;
	private static final int MAX_STATUS = 599;

	@Override
	protected void service(HttpServletRequest request, HttpServletResponse response)
			throws ServletException, IOException {

		String path = request.getPathInfo();
		String variant = (path == null) ? "" : path.substring(path.lastIndexOf('/') + 1);

		int defaultStatus;
		switch (variant) {
		case "plain":
		case "flush":
		case "flush-stream":
		case "flush-close":
			defaultStatus = HttpServletResponse.SC_NO_CONTENT;
			break;
		case "flush-length":
			defaultStatus = HttpServletResponse.SC_CREATED;
			break;
		case "body":
			defaultStatus = HttpServletResponse.SC_OK;
			break;
		default:
			response.sendError(HttpServletResponse.SC_NOT_FOUND);
			return;
		}

		int status = parseStatus(request.getParameter("status"), defaultStatus);
		if (status < 0) {
			response.sendError(HttpServletResponse.SC_BAD_REQUEST);
			return;
		}

		response.setStatus(status);

		switch (variant) {
		case "plain":
			break;

		case "flush":
			response.flushBuffer();
			break;

		case "flush-stream":
			response.flushBuffer();
			response.getOutputStream();
			response.flushBuffer();
			break;

		case "flush-length":
			response.setContentLength(0);
			response.flushBuffer();
			break;

		case "flush-close":
			response.flushBuffer();
			response.getOutputStream().close();
			break;

		case "body":
			response.getWriter().write("x");
			response.flushBuffer();
			break;

		default:
			break;
		}
	}

	/**
	 * Returns the status to use, or -1 if the "status" parameter is present but not a number
	 * in the range MIN_STATUS to MAX_STATUS.
	 */
	private static int parseStatus(String value, int defaultStatus) {
		if (value == null || value.isEmpty()) {
			return defaultStatus;
		}
		try {
			int status = Integer.parseInt(value);
			return (status >= MIN_STATUS && status <= MAX_STATUS) ? status : -1;
		} catch (NumberFormatException e) {
			return -1;
		}
	}
}
