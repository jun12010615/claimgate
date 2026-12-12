package cg.ins.ss.ss01.web;

import java.util.ArrayList;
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
import cg.ins.ss.ss01.service.ss01_001_tAiService;

/**
 * <pre>
 * @title   심사 등록 > AI 심사 보조
 * @desc    ss01_001_tAiController (응답: dsAiM 1행 또는 0행, dsAiD 항목, dsAiPast 같은 증권 과거 사고)
 * @package cg.ins.ss.ss01.web
 * </pre>
 *
 * @since   2026. 12. 12.
 */
@Controller
public class ss01_001_tAiController {

	@Resource(name = "ss01_001_tAiService")
	private ss01_001_tAiService aiService;

	/*
	 * 최근 AI 검토 결과 조회
	 */
	@RequestMapping(value = "/ss01_001_t/selectAi.do", method = RequestMethod.POST)
	public void selectAi(HttpServletRequest request, HttpServletResponse response) throws Exception {
		NxRequest nxReq = new NxRequest();
		NxResponse nxRes = new NxResponse();

		try {
			nxReq.receivePlatformData(request);
			send(nxRes, aiService.selectAi(nxReq.getVariable(), nxReq.getUser()));
			nxRes.sendPlatformData(response);
		} catch (Exception e) {
			nxRes.sendException(response, e);
		}
	}

	/*
	 * AI 검토 요청
	 */
	@RequestMapping(value = "/ss01_001_t/requestAi.do", method = RequestMethod.POST)
	public void requestAi(HttpServletRequest request, HttpServletResponse response) throws Exception {
		NxRequest nxReq = new NxRequest();
		NxResponse nxRes = new NxResponse();

		try {
			nxReq.receivePlatformData(request);
			send(nxRes, aiService.requestAi(nxReq.getVariable(), nxReq.getUser()));
			nxRes.sendPlatformData(response);
		} catch (Exception e) {
			nxRes.sendException(response, e);
		}
	}

	/*
	 * AI 항목 평가 (도움됨/틀림/취소)
	 */
	@RequestMapping(value = "/ss01_001_t/saveAiPyeongga.do", method = RequestMethod.POST)
	public void saveAiPyeongga(HttpServletRequest request, HttpServletResponse response) throws Exception {
		NxRequest nxReq = new NxRequest();
		NxResponse nxRes = new NxResponse();

		try {
			nxReq.receivePlatformData(request);
			aiService.saveAiPyeongga(nxReq.getVariable(), nxReq.getUser());
			nxRes.sendPlatformData(response);
		} catch (Exception e) {
			nxRes.sendException(response, e);
		}
	}

	/** 서비스 결과 { M, D, P } → dsAiM(0~1행) / dsAiD / dsAiPast. 결재 화면 컨트롤러도 같은 형식으로 응답 */
	@SuppressWarnings("unchecked")
	static void send(NxResponse nxRes, Map<String, Object> res) {
		Map<String, Object> m = (Map<String, Object>) res.get("M");
		List<Map<String, Object>> mList = new ArrayList<>();
		if (m != null) {
			mList.add(m);
		}
		nxRes.setDataSet(mList, "dsAiM");
		nxRes.setDataSet((List<Map<String, Object>>) res.get("D"), "dsAiD");
		// 같은 증권의 과거 사고 (사고번호가 응답에 실리므로 접속기록에도 정보주체로 함께 남음)
		List<Map<String, Object>> p = (List<Map<String, Object>>) res.get("P");
		nxRes.setDataSet(p == null ? new ArrayList<>() : p, "dsAiPast");
	}
}
