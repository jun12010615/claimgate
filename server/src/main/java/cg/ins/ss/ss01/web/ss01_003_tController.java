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
import cg.ins.ss.ss01.service.ss01_003_tService;

/**
 * <pre>
 * @title   AI 품질 현황
 * @desc    ss01_003_tController
 * @package cg.ins.ss.ss01.web
 * </pre>
 *
 * @since   2026. 12. 12.
 * =================== 변경 내역 ==================
 * 날짜              변경자      내용
 * ------------------------------------------------
 * 2026. 12. 12.     강준일      최초작성
 */
@Controller
public class ss01_003_tController {

	@Resource(name = "ss01_003_tService")
	private ss01_003_tService ss01_003_tService;

	/*
	 * 프롬프트 버전·모델별 품질 지표
	 */
	@RequestMapping(value = "/ss01_003_t/selectMain.do", method = RequestMethod.POST)
	public void selectMain(HttpServletRequest request, HttpServletResponse response) throws Exception {
		NxRequest nxReq = new NxRequest();
		NxResponse nxRes = new NxResponse();

		try {
			nxReq.receivePlatformData(request);
			List<Map<String, Object>> list = ss01_003_tService.selectMain(nxReq.getVariable(), nxReq.getUser());

			nxRes.setDataSet(list, "dsResult");
			nxRes.sendPlatformData(response);
		} catch (Exception e) {
			nxRes.sendException(response, e);
		}
	}

	/*
	 * 평가된 항목 목록 (기본: 틀림)
	 */
	@RequestMapping(value = "/ss01_003_t/selectPyeongga.do", method = RequestMethod.POST)
	public void selectPyeongga(HttpServletRequest request, HttpServletResponse response) throws Exception {
		NxRequest nxReq = new NxRequest();
		NxResponse nxRes = new NxResponse();

		try {
			nxReq.receivePlatformData(request);
			List<Map<String, Object>> list = ss01_003_tService.selectPyeongga(nxReq.getVariable(), nxReq.getUser());

			nxRes.setDataSet(list, "dsResult");
			nxRes.sendPlatformData(response);
		} catch (Exception e) {
			nxRes.sendException(response, e);
		}
	}
}
