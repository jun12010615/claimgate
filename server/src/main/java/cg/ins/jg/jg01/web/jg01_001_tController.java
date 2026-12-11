package cg.ins.jg.jg01.web;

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
import cg.ins.jg.bank.service.MockEunhaengService;
import cg.ins.jg.jg01.service.jg01_001_tService;

/**
 * <pre>
 * @title   지급 현황·대사
 * @desc    jg01_001_tController
 * @package cg.ins.jg.jg01.web
 * </pre>
 *
 * @since   2026. 12. 11.
 * =================== 변경 내역 ==================
 * 날짜              변경자      내용
 * ------------------------------------------------
 * 2026. 12. 11.     강준일      최초작성
 */
@Controller
public class jg01_001_tController {

	@Resource(name = "jg01_001_tService")
	private jg01_001_tService jg01_001_tService;

	@Resource(name = "mockEunhaengService")
	private MockEunhaengService mockEunhaengService;

	/*
	 * 지급 현황 조회
	 */
	@RequestMapping(value = "/jg01_001_t/selectMain.do", method = RequestMethod.POST)
	public void selectMain(HttpServletRequest request, HttpServletResponse response) throws Exception {
		NxRequest nxReq = new NxRequest();
		NxResponse nxRes = new NxResponse();

		try {
			nxReq.receivePlatformData(request);
			List<Map<String, Object>> list = jg01_001_tService.selectMain(nxReq.getVariable());

			nxRes.setDataSet(list, "dsResult");
			nxRes.sendPlatformData(response);
		} catch (Exception e) {
			nxRes.sendException(response, e);
		}
	}

	/*
	 * 기준일 대사 결과 + 실행 요약
	 */
	@RequestMapping(value = "/jg01_001_t/selectDaesa.do", method = RequestMethod.POST)
	public void selectDaesa(HttpServletRequest request, HttpServletResponse response) throws Exception {
		NxRequest nxReq = new NxRequest();
		NxResponse nxRes = new NxResponse();

		try {
			nxReq.receivePlatformData(request);
			Map<String, Object> param = nxReq.getVariable();

			nxRes.setDataSet(jg01_001_tService.selectDaesa(param), "dsDaesa");
			nxRes.setDataSet(jg01_001_tService.selectDaesaM(param), "dsDaesaM");
			nxRes.sendPlatformData(response);
		} catch (Exception e) {
			nxRes.sendException(response, e);
		}
	}

	/*
	 * 은행 전송 (01 → 02)
	 */
	@RequestMapping(value = "/jg01_001_t/saveSend.do", method = RequestMethod.POST)
	public void saveSend(HttpServletRequest request, HttpServletResponse response) throws Exception {
		NxRequest nxReq = new NxRequest();
		NxResponse nxRes = new NxResponse();

		try {
			nxReq.receivePlatformData(request);
			int cnt = jg01_001_tService.saveSend(nxReq.getVariable(), nxReq.getUser());

			nxRes.setVariable("CNT", String.valueOf(cnt));
			nxRes.sendPlatformData(response);
		} catch (Exception e) {
			nxRes.sendException(response, e);
		}
	}

	/*
	 * 모의 은행 처리결과 적재 (시연용)
	 */
	@RequestMapping(value = "/jg01_001_t/saveMockBank.do", method = RequestMethod.POST)
	public void saveMockBank(HttpServletRequest request, HttpServletResponse response) throws Exception {
		NxRequest nxReq = new NxRequest();
		NxResponse nxRes = new NxResponse();

		try {
			nxReq.receivePlatformData(request);
			int cnt = mockEunhaengService.saveCheori(nxReq.getVariable(), nxReq.getUser());

			nxRes.setVariable("CNT", String.valueOf(cnt));
			nxRes.sendPlatformData(response);
		} catch (Exception e) {
			nxRes.sendException(response, e);
		}
	}

	/*
	 * 일일 대사 실행 (기준일 DAESA_DT, 재실행 가능)
	 */
	@RequestMapping(value = "/jg01_001_t/saveDaesa.do", method = RequestMethod.POST)
	public void saveDaesa(HttpServletRequest request, HttpServletResponse response) throws Exception {
		NxRequest nxReq = new NxRequest();
		NxResponse nxRes = new NxResponse();

		try {
			nxReq.receivePlatformData(request);
			Map<String, Object> summary = jg01_001_tService.saveDaesa(nxReq.getVariable(), nxReq.getUser());

			nxRes.setDataSet(List.of(summary), "dsResult");
			nxRes.sendPlatformData(response);
		} catch (Exception e) {
			nxRes.sendException(response, e);
		}
	}
}
