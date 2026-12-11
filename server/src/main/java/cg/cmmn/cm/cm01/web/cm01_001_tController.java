package cg.cmmn.cm.cm01.web;

import java.util.List;
import java.util.Map;

import javax.annotation.Resource;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;

import cg.cmmn.cm.cm01.service.cm01_001_tService;
import cg.cmmn.nexacro.NxRequest;
import cg.cmmn.nexacro.NxResponse;

/**
 * <pre>
 * @title   사용자 관리
 * @desc    cm01_001_tController
 * @package cg.cmmn.cm.cm01.web
 * </pre>
 *
 * 임시 비밀번호는 응답에만 실어 보내고 로그·DB에는 해시만 남긴다.
 *
 * @since   2026. 12. 12.
 * =================== 변경 내역 ==================
 * 날짜              변경자      내용
 * ------------------------------------------------
 * 2026. 12. 12.     강준일      최초작성
 */
@Controller
public class cm01_001_tController {

	@Resource(name = "cm01_001_tService")
	private cm01_001_tService cm01_001_tService;

	/*
	 * 사용자 목록 조회
	 */
	@RequestMapping(value = "/cm01_001_t/selectMain.do", method = RequestMethod.POST)
	public void selectMain(HttpServletRequest request, HttpServletResponse response) throws Exception {
		NxRequest nxReq = new NxRequest();
		NxResponse nxRes = new NxResponse();

		try {
			nxReq.receivePlatformData(request);
			Map<String, Object> map = nxReq.getVariable();

			List<Map<String, Object>> list = cm01_001_tService.selectMain(map, nxReq.getUser());

			nxRes.setDataSet(list, "dsResult");
			nxRes.sendPlatformData(response);
		} catch (Exception e) {
			nxRes.sendException(response, e);
		}
	}

	/*
	 * 저장 (등록 / 수정) → 등록한 사용자의 임시 비밀번호(dsTempPw)
	 */
	@RequestMapping(value = "/cm01_001_t/saveMain.do", method = RequestMethod.POST)
	public void saveMain(HttpServletRequest request, HttpServletResponse response) throws Exception {
		NxRequest nxReq = new NxRequest();
		NxResponse nxRes = new NxResponse();

		try {
			nxReq.receivePlatformData(request);
			List<Map<String, Object>> dsMain = nxReq.getDS("dsMain");

			List<Map<String, Object>> tempList = cm01_001_tService.saveMain(dsMain, nxReq.getUser());

			nxRes.setDataSet(tempList, "dsTempPw");
			nxRes.sendPlatformData(response);
		} catch (Exception e) {
			nxRes.sendException(response, e);
		}
	}

	/*
	 * 비밀번호 초기화 → 임시 비밀번호(TEMP_PASSWORD)
	 */
	@RequestMapping(value = "/cm01_001_t/saveResetPassword.do", method = RequestMethod.POST)
	public void saveResetPassword(HttpServletRequest request, HttpServletResponse response) throws Exception {
		NxRequest nxReq = new NxRequest();
		NxResponse nxRes = new NxResponse();

		try {
			nxReq.receivePlatformData(request);
			String temp = cm01_001_tService.saveResetPassword(nxReq.getVariable(), nxReq.getUser());

			nxRes.setVariable("TEMP_PASSWORD", temp);
			nxRes.sendPlatformData(response);
		} catch (Exception e) {
			nxRes.sendException(response, e);
		}
	}

	/*
	 * 잠금 해제
	 */
	@RequestMapping(value = "/cm01_001_t/saveUnlock.do", method = RequestMethod.POST)
	public void saveUnlock(HttpServletRequest request, HttpServletResponse response) throws Exception {
		NxRequest nxReq = new NxRequest();
		NxResponse nxRes = new NxResponse();

		try {
			nxReq.receivePlatformData(request);
			cm01_001_tService.saveUnlock(nxReq.getVariable(), nxReq.getUser());

			nxRes.sendPlatformData(response);
		} catch (Exception e) {
			nxRes.sendException(response, e);
		}
	}
}
