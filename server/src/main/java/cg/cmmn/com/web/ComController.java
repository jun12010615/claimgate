package cg.cmmn.com.web;

import java.util.List;
import java.util.Map;

import javax.annotation.Resource;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;

import cg.cmmn.com.service.ComService;
import cg.cmmn.nexacro.NxRequest;
import cg.cmmn.nexacro.NxResponse;

/**
 * <pre>
 * @title   공통 조회 (공통코드, 검색 팝업 단일 조회)
 * @desc    ComController
 * @package cg.cmmn.com.web
 * </pre>
 *
 * @since   2026. 12. 11.
 * =================== 변경 내역 ==================
 * 날짜              변경자      내용
 * ------------------------------------------------
 * 2026. 12. 11.     강준일      최초작성
 */
@Controller
public class ComController {

	@Resource(name = "comService")
	private ComService comService;

	/*
	 * 공통코드 조회 (GROUP_CDS="SG010,SG020")
	 */
	@RequestMapping(value = "/com/com/selectComCode.do", method = RequestMethod.POST)
	public void selectComCode(HttpServletRequest request, HttpServletResponse response) throws Exception {
		NxRequest nxReq = new NxRequest();
		NxResponse nxRes = new NxResponse();

		try {
			nxReq.receivePlatformData(request);
			List<Map<String, Object>> list = comService.selectComCode(nxReq.getString("GROUP_CDS"));

			nxRes.setDataSet(list, "dsResult");
			nxRes.sendPlatformData(response);
		} catch (Exception e) {
			nxRes.sendException(response, e);
		}
	}

	/*
	 * 단일 리스트 조회 (SQL_ID: 허용된 네임스페이스의 SELECT만)
	 */
	@RequestMapping(value = "/com/com/selectList.do", method = RequestMethod.POST)
	public void selectList(HttpServletRequest request, HttpServletResponse response) throws Exception {
		NxRequest nxReq = new NxRequest();
		NxResponse nxRes = new NxResponse();

		try {
			nxReq.receivePlatformData(request);
			List<Map<String, Object>> list = comService.selectList(nxReq.getVariable());

			nxRes.setDataSet(list, "dsResult");
			nxRes.sendPlatformData(response);
		} catch (Exception e) {
			nxRes.sendException(response, e);
		}
	}
}
