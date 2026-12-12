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
import cg.ins.ss.ss01.service.ss01_002_tService;

/**
 * <pre>
 * @title   심사 결재
 * @desc    ss01_002_tController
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
public class ss01_002_tController {

	@Resource(name = "ss01_002_tService")
	private ss01_002_tService ss01_002_tService;

	/*
	 * 결재 목록 조회
	 */
	@RequestMapping(value = "/ss01_002_t/selectMain.do", method = RequestMethod.POST)
	public void selectMain(HttpServletRequest request, HttpServletResponse response) throws Exception {
		NxRequest nxReq = new NxRequest();
		NxResponse nxRes = new NxResponse();

		try {
			nxReq.receivePlatformData(request);
			List<Map<String, Object>> list = ss01_002_tService.selectMain(nxReq.getVariable());

			nxRes.setDataSet(list, "dsResult");
			nxRes.sendPlatformData(response);
		} catch (Exception e) {
			nxRes.sendException(response, e);
		}
	}

	/*
	 * 사정사의 AI 검토 결과 조회 (새 호출 없음). 응답: dsAiM 0~1행, dsAiD 항목
	 */
	@RequestMapping(value = "/ss01_002_t/selectAi.do", method = RequestMethod.POST)
	public void selectAi(HttpServletRequest request, HttpServletResponse response) throws Exception {
		NxRequest nxReq = new NxRequest();
		NxResponse nxRes = new NxResponse();

		try {
			nxReq.receivePlatformData(request);
			ss01_001_tAiController.send(nxRes, ss01_002_tService.selectAi(nxReq.getVariable(), nxReq.getUser()));
			nxRes.sendPlatformData(response);
		} catch (Exception e) {
			nxRes.sendException(response, e);
		}
	}

	/*
	 * AI 항목 평가 (도움됨/틀림/취소)
	 */
	@RequestMapping(value = "/ss01_002_t/saveAiPyeongga.do", method = RequestMethod.POST)
	public void saveAiPyeongga(HttpServletRequest request, HttpServletResponse response) throws Exception {
		NxRequest nxReq = new NxRequest();
		NxResponse nxRes = new NxResponse();

		try {
			nxReq.receivePlatformData(request);
			ss01_002_tService.saveAiPyeongga(nxReq.getVariable(), nxReq.getUser());
			nxRes.sendPlatformData(response);
		} catch (Exception e) {
			nxRes.sendException(response, e);
		}
	}

	/*
	 * 승인 (멱등: 같은 IDEM_KEY 재요청은 처음 결과 반환)
	 */
	@RequestMapping(value = "/ss01_002_t/saveApprove.do", method = RequestMethod.POST)
	public void saveApprove(HttpServletRequest request, HttpServletResponse response) throws Exception {
		NxRequest nxReq = new NxRequest();
		NxResponse nxRes = new NxResponse();

		try {
			nxReq.receivePlatformData(request);
			Map<String, Object> result = ss01_002_tService.saveApprove(nxReq.getVariable(), nxReq.getUser());

			nxRes.setDataSet(List.of(result), "dsResult");
			nxRes.sendPlatformData(response);
		} catch (Exception e) {
			nxRes.sendException(response, e);
		}
	}

	/*
	 * 반려
	 */
	@RequestMapping(value = "/ss01_002_t/saveReject.do", method = RequestMethod.POST)
	public void saveReject(HttpServletRequest request, HttpServletResponse response) throws Exception {
		NxRequest nxReq = new NxRequest();
		NxResponse nxRes = new NxResponse();

		try {
			nxReq.receivePlatformData(request);
			ss01_002_tService.saveReject(nxReq.getVariable(), nxReq.getUser());

			nxRes.sendPlatformData(response);
		} catch (Exception e) {
			nxRes.sendException(response, e);
		}
	}
}
