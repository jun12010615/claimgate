package cg.ins.cmmn.cheombu.web;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.annotation.Resource;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.multipart.MultipartHttpServletRequest;

import cg.cmmn.exception.BizException;
import cg.cmmn.log.AccessLogContext;
import cg.cmmn.nexacro.NxErrorCode;
import cg.cmmn.nexacro.NxRequest;
import cg.cmmn.nexacro.NxResponse;
import cg.ins.cmmn.cheombu.service.CheombuService;

/**
 * <pre>
 * @title   사고 첨부 서류 (화면 공통)
 * @desc    CheombuController (응답: dsCheombu 목록 + CAN_UPLOAD_YN)
 * @package cg.ins.cmmn.cheombu.web
 * </pre>
 *
 * 왜 URL을 화면마다 두나
 * <pre>
 *  /{화면ID}/xxxCheombu.do 로 두면 AuthInterceptor가 "그 화면의 메뉴 권한"을 그대로 검사한다.
 *  같은 사고라도 화면마다 볼 수 있는 사람이 다르므로(접수·심사·결재) 서비스에 화면 ID를 넘겨 화면별 규칙을 적용
 * </pre>
 *
 * 넥사크로 통신
 * <pre>
 *  - 업로드: FileUpTransfer → multipart (파일 + 폼 필드). 응답은 일반 화면과 같은 넥사크로 XML (ErrorCode·ErrorMsg)
 *  - 다운로드: FileDownTransfer → form POST. 응답은 파일 자체. 실패하면 HTTP 오류 코드 + 짧은 문구
 *    (HTML5에서는 숨은 iframe으로 받아 화면이 오류를 알 수 없으므로, 볼 수 있는지는 목록 조회 단계에서 먼저 걸러진다)
 * </pre>
 *
 * @since   2026. 12. 12.
 */
@Controller
public class CheombuController {

	private static final Logger LOG = LoggerFactory.getLogger(CheombuController.class);

	private static final Pattern PGM_URL = Pattern.compile("^/([a-z]{2}\\d{2}_\\d{3}_t)/[A-Za-z]+\\.do$");

	@Resource(name = "cheombuService")
	private CheombuService cheombuService;

	/*
	 * 첨부 목록
	 */
	@RequestMapping(value = {"/sg01_001_t/selectCheombu.do", "/ss01_001_t/selectCheombu.do", "/ss01_002_t/selectCheombu.do"},
			method = RequestMethod.POST)
	public void selectCheombu(HttpServletRequest request, HttpServletResponse response) throws Exception {
		NxRequest nxReq = new NxRequest();
		NxResponse nxRes = new NxResponse();

		try {
			nxReq.receivePlatformData(request);
			send(nxRes, cheombuService.selectCheombu(pgmId(request), nxReq.getVariable(), nxReq.getUser()));
			nxRes.sendPlatformData(response);
		} catch (Exception e) {
			nxRes.sendException(response, e);
		}
	}

	/*
	 * 업로드 (multipart)
	 */
	@RequestMapping(value = {"/sg01_001_t/saveCheombu.do", "/ss01_001_t/saveCheombu.do"}, method = RequestMethod.POST)
	public void saveCheombu(HttpServletRequest request, HttpServletResponse response) throws Exception {
		NxRequest nxReq = new NxRequest();
		NxResponse nxRes = new NxResponse();

		try {
			nxReq.receiveFormData(request);   // 지연 파싱: 크기 초과 등 파싱 오류가 여기서 남
			send(nxRes, cheombuService.saveCheombu(pgmId(request), nxReq.getVariable(), files(request), nxReq.getUser()));
			nxRes.sendPlatformData(response);
		} catch (MultipartException e) {
			LOG.warn("첨부 업로드 파싱 실패: {}", e.getMessage());
			nxRes.sendException(response, new BizException("첨부 파일이 너무 크거나 형식이 올바르지 않습니다. (파일 1개 10MB까지)"));
		} catch (Exception e) {
			nxRes.sendException(response, e);
		}
	}

	/*
	 * 삭제 (표시만)
	 */
	@RequestMapping(value = {"/sg01_001_t/deleteCheombu.do", "/ss01_001_t/deleteCheombu.do"}, method = RequestMethod.POST)
	public void deleteCheombu(HttpServletRequest request, HttpServletResponse response) throws Exception {
		NxRequest nxReq = new NxRequest();
		NxResponse nxRes = new NxResponse();

		try {
			nxReq.receivePlatformData(request);
			send(nxRes, cheombuService.deleteCheombu(pgmId(request), nxReq.getVariable(), nxReq.getUser()));
			nxRes.sendPlatformData(response);
		} catch (Exception e) {
			nxRes.sendException(response, e);
		}
	}

	/*
	 * 다운로드 (form POST → 파일). 접속기록 수행 구분 D
	 */
	@RequestMapping(value = {"/sg01_001_t/downloadCheombu.do", "/ss01_001_t/downloadCheombu.do", "/ss01_002_t/downloadCheombu.do"},
			method = RequestMethod.POST)
	public void downloadCheombu(HttpServletRequest request, HttpServletResponse response) throws IOException {
		NxRequest nxReq = new NxRequest();
		try {
			nxReq.receiveFormData(request);
			CheombuService.Download d = cheombuService.downloadCheombu(pgmId(request), nxReq.getVariable(), nxReq.getUser());

			response.setContentType("application/octet-stream");
			response.setHeader(HttpHeaders.CONTENT_DISPOSITION,
					ContentDisposition.builder("attachment").filename(d.fileNm(), StandardCharsets.UTF_8).build().toString());
			response.setHeader("X-Content-Type-Options", "nosniff");
			response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
			response.setContentLengthLong(d.size());
			Files.copy(d.path(), response.getOutputStream());
			AccessLogContext.result(NxErrorCode.OK, 1);
		} catch (BizException e) {
			AccessLogContext.result(NxErrorCode.BIZ_ERROR, 0);
			sendText(response, HttpServletResponse.SC_NOT_FOUND, e.getMessage());
		} catch (Exception e) {
			LOG.error("첨부 다운로드 실패: {}", request.getRequestURI(), e);
			AccessLogContext.result(NxErrorCode.SYSTEM_ERROR, 0);
			sendText(response, HttpServletResponse.SC_INTERNAL_SERVER_ERROR, "서류를 내려받지 못했습니다.");
		}
	}

	/* ------------------------------------------------------------------ 내부 */

	private static String pgmId(HttpServletRequest request) {
		Matcher m = PGM_URL.matcher(request.getRequestURI().substring(request.getContextPath().length()));
		return m.matches() ? m.group(1) : "";
	}

	private static List<MultipartFile> files(HttpServletRequest request) {
		List<MultipartFile> list = new ArrayList<>();
		if (request instanceof MultipartHttpServletRequest mr) {
			mr.getMultiFileMap().values().forEach(list::addAll);
		}
		list.removeIf(f -> f == null || (f.isEmpty() && (f.getOriginalFilename() == null || f.getOriginalFilename().isEmpty())));
		return list;
	}

	@SuppressWarnings("unchecked")
	private static void send(NxResponse nxRes, Map<String, Object> res) {
		nxRes.setDataSet((List<Map<String, Object>>) res.get("LIST"), "dsCheombu");
		nxRes.setVariable("CAN_UPLOAD_YN", (String) res.get("CAN_UPLOAD_YN"));
	}

	private static void sendText(HttpServletResponse response, int status, String msg) throws IOException {
		if (response.isCommitted()) {
			return;
		}
		response.reset();
		response.setStatus(status);
		response.setContentType("text/plain; charset=UTF-8");
		response.getWriter().write(msg == null ? "" : msg);
	}
}
