package cg.ins.ss.ss01.web;

import java.util.List;
import java.util.Map;

import javax.annotation.Resource;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;

import cg.cmmn.nexacro.NxRequest;
import cg.cmmn.nexacro.NxResponse;
import cg.ins.ss.ss01.service.ss01_001_tService;

/**
 * <pre>
 * @title   심사 등록
 * @desc    ss01_001_tController
 * @package cg.ins.ss.ss01.web
 * </pre>
 *
 * @since   2026. 12. 11.
 * =================== 변경 내역 ==================
 * 날짜              변경자      내용
 * ------------------------------------------------
 * 2026. 12. 11.     강준일      최초작성
 */
@Controller
public class ss01_001_tController {

	@Resource(name = "ss01_001_tService")
	private ss01_001_tService ss01_001_tService;

	/*
	 * 심사 대상 목록 조회
	 */
	@RequestMapping(value = "/ss01_001_t/selectMain.do", method = RequestMethod.POST)
	public void selectMain(HttpServletRequest request, HttpServletResponse response) throws Exception {
		NxRequest nxReq = new NxRequest();
		NxResponse nxRes = new NxResponse();

		try {
			nxReq.receivePlatformData(request);
			List<Map<String, Object>> list = ss01_001_tService.selectMain(nxReq.getVariable());

			nxRes.setDataSet(list, "dsResult");
			nxRes.sendPlatformData(response);
		} catch (Exception e) {
			nxRes.sendException(response, e);
		}
	}

	/*
	 * 심사 시작 (20 → 30)
	 */
	@RequestMapping(value = "/ss01_001_t/saveStart.do", method = RequestMethod.POST)
	public void saveStart(HttpServletRequest request, HttpServletResponse response) throws Exception {
		NxRequest nxReq = new NxRequest();
		NxResponse nxRes = new NxResponse();

		try {
			nxReq.receivePlatformData(request);
			ss01_001_tService.saveStart(nxReq.getVariable(), nxReq.getUser());

			nxRes.sendPlatformData(response);
		} catch (Exception e) {
			nxRes.sendException(response, e);
		}
	}

	/*
	 * 심사 내용 저장 (30 유지)
	 */
	@RequestMapping(value = "/ss01_001_t/saveMain.do", method = RequestMethod.POST)
	public void saveMain(HttpServletRequest request, HttpServletResponse response) throws Exception {
		NxRequest nxReq = new NxRequest();
		NxResponse nxRes = new NxResponse();

		try {
			nxReq.receivePlatformData(request);
			ss01_001_tService.saveMain(nxReq.getVariable(), nxReq.getUser());

			nxRes.sendPlatformData(response);
		} catch (Exception e) {
			nxRes.sendException(response, e);
		}
	}

	/*
	 * 심사 내용 저장 + 결재요청 (30 → 40)
	 */
	@RequestMapping(value = "/ss01_001_t/saveRequest.do", method = RequestMethod.POST)
	public void saveRequest(HttpServletRequest request, HttpServletResponse response) throws Exception {
		NxRequest nxReq = new NxRequest();
		NxResponse nxRes = new NxResponse();

		try {
			nxReq.receivePlatformData(request);
			ss01_001_tService.saveRequest(nxReq.getVariable(), nxReq.getUser());

			nxRes.sendPlatformData(response);
		} catch (Exception e) {
			nxRes.sendException(response, e);
		}
	}
}
