package cg.ins.sg.sg01.web;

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
import cg.ins.sg.sg01.service.sg01_001_tService;

/**
 * <pre>
 * @title   사고 접수·배정
 * @desc    sg01_001_tController
 * @package cg.ins.sg.sg01.web
 * </pre>
 *
 * @since   2026. 12. 11.
 * @version 1.0
 * =================== 변경 내역 ==================
 * 날짜              변경자      내용
 * ------------------------------------------------
 * 2026. 12. 11.     강준일      최초작성
 */
@Controller
public class sg01_001_tController {

	@Resource(name = "sg01_001_tService")
	private sg01_001_tService sg01_001_tService;

	/*
	 * 사고 목록 조회
	 */
	@RequestMapping(value = "/sg01_001_t/selectMain.do", method = RequestMethod.POST)
	public void selectMain(HttpServletRequest request, HttpServletResponse response) throws Exception {
		NxRequest nxReq = new NxRequest();
		NxResponse nxRes = new NxResponse();

		try {
			nxReq.receivePlatformData(request);
			Map<String, Object> map = nxReq.getVariable();

			List<Map<String, Object>> list = sg01_001_tService.selectMain(map);

			nxRes.setDataSet(list, "dsResult");
			nxRes.sendPlatformData(response);
		} catch (Exception e) {
			nxRes.sendException(response, e);
		}
	}

	/*
	 * 저장 (접수 / 내용수정·배정 / 접수취소)
	 */
	@RequestMapping(value = "/sg01_001_t/saveMain.do", method = RequestMethod.POST)
	public void saveMain(HttpServletRequest request, HttpServletResponse response) throws Exception {
		NxRequest nxReq = new NxRequest();
		NxResponse nxRes = new NxResponse();

		try {
			nxReq.receivePlatformData(request);
			List<Map<String, Object>> dsMain = nxReq.getDS("dsMain");

			sg01_001_tService.saveMain(dsMain, nxReq.getUser());

			nxRes.sendPlatformData(response);
		} catch (Exception e) {
			nxRes.sendException(response, e);
		}
	}
}
