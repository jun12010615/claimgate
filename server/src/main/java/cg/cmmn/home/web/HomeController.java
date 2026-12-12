package cg.cmmn.home.web;

import java.util.List;
import java.util.Map;

import javax.annotation.Resource;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;

import cg.cmmn.home.service.HomeService;
import cg.cmmn.nexacro.NxRequest;
import cg.cmmn.nexacro.NxResponse;

/**
 * <pre>
 * @title   홈 "내 할 일"
 * @desc    HomeController
 * @package cg.cmmn.home.web
 * </pre>
 *
 * URL이 화면 ID 형식(/xx00_000_t/...)이 아니므로 AuthInterceptor는 세션·계정만 확인한다.
 * 화면 권한 대신 서비스가 세션 역할로 조회 범위를 정한다 (남의 담당·다른 팀 건수는 계산하지 않음).
 *
 * @since   2026. 12. 12.
 * =================== 변경 내역 ==================
 * 날짜              변경자      내용
 * ------------------------------------------------
 * 2026. 12. 12.     강준일      최초작성
 */
@Controller
public class HomeController {

	@Resource(name = "homeService")
	private HomeService homeService;

	/*
	 * 내 할 일 (역할별 처리 대기 건수)
	 */
	@RequestMapping(value = "/home/selectMyTask.do", method = RequestMethod.POST)
	public void selectMyTask(HttpServletRequest request, HttpServletResponse response) throws Exception {
		NxRequest nxReq = new NxRequest();
		NxResponse nxRes = new NxResponse();

		try {
			nxReq.receivePlatformData(request);
			List<Map<String, Object>> list = homeService.selectMyTask(nxReq.getVariable(), nxReq.getUser());

			nxRes.setDataSet(list, "dsResult");
			nxRes.sendPlatformData(response);
		} catch (Exception e) {
			nxRes.sendException(response, e);
		}
	}
}
