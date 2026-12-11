package cg.cmmn.cm.cm01.web;

import java.util.List;
import java.util.Map;

import javax.annotation.Resource;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;

import cg.cmmn.cm.cm01.service.cm01_002_tService;
import cg.cmmn.nexacro.NxRequest;
import cg.cmmn.nexacro.NxResponse;

/**
 * <pre>
 * @title   접속기록 조회
 * @desc    cm01_002_tController
 * @package cg.cmmn.cm.cm01.web
 * </pre>
 *
 * @since   2026. 12. 12.
 * =================== 변경 내역 ==================
 * 날짜              변경자      내용
 * ------------------------------------------------
 * 2026. 12. 12.     강준일      최초작성
 */
@Controller
public class cm01_002_tController {

	@Resource(name = "cm01_002_tService")
	private cm01_002_tService cm01_002_tService;

	/*
	 * 로그인 이력 조회
	 */
	@RequestMapping(value = "/cm01_002_t/selectLogin.do", method = RequestMethod.POST)
	public void selectLogin(HttpServletRequest request, HttpServletResponse response) throws Exception {
		NxRequest nxReq = new NxRequest();
		NxResponse nxRes = new NxResponse();

		try {
			nxReq.receivePlatformData(request);
			List<Map<String, Object>> list = cm01_002_tService.selectLogin(nxReq.getVariable(), nxReq.getUser());

			nxRes.setDataSet(list, "dsResult");
			nxRes.sendPlatformData(response);
		} catch (Exception e) {
			nxRes.sendException(response, e);
		}
	}

	/*
	 * 개인정보 접속기록 조회
	 */
	@RequestMapping(value = "/cm01_002_t/selectJeopsok.do", method = RequestMethod.POST)
	public void selectJeopsok(HttpServletRequest request, HttpServletResponse response) throws Exception {
		NxRequest nxReq = new NxRequest();
		NxResponse nxRes = new NxResponse();

		try {
			nxReq.receivePlatformData(request);
			List<Map<String, Object>> list = cm01_002_tService.selectJeopsok(nxReq.getVariable(), nxReq.getUser());

			nxRes.setDataSet(list, "dsResult");
			nxRes.setVariable("DAERYANG_CNT", String.valueOf(cm01_002_tService.DAERYANG_CNT));
			nxRes.sendPlatformData(response);
		} catch (Exception e) {
			nxRes.sendException(response, e);
		}
	}

	/*
	 * 화면 콤보
	 */
	@RequestMapping(value = "/cm01_002_t/selectPgmCbo.do", method = RequestMethod.POST)
	public void selectPgmCbo(HttpServletRequest request, HttpServletResponse response) throws Exception {
		NxRequest nxReq = new NxRequest();
		NxResponse nxRes = new NxResponse();

		try {
			nxReq.receivePlatformData(request);
			List<Map<String, Object>> list = cm01_002_tService.selectPgmCbo(nxReq.getVariable(), nxReq.getUser());

			nxRes.setDataSet(list, "dsResult");
			nxRes.sendPlatformData(response);
		} catch (Exception e) {
			nxRes.sendException(response, e);
		}
	}
}
