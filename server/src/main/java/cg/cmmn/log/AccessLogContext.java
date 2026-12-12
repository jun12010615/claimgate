package cg.cmmn.log;

import javax.servlet.http.HttpServletRequest;

import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;

import cg.cmmn.nexacro.NxPlatformData;

/**
 * 접속기록용으로 "이 요청에서 무엇을 받고 무엇을 돌려줬는지"를 요청 속성에 잠시 보관한다.
 * <p>
 * 컨트롤러마다 기록 코드를 넣지 않기 위해, 모든 화면이 거치는 NxRequest(받을 때)·NxResponse(보낼 때)가 여기에 남기고
 * {@link cg.cmmn.interceptor.JeopsokLogInterceptor}가 요청이 끝난 뒤 한 번에 꺼내 기록한다.
 */
public final class AccessLogContext {

	public static final String REQ_DATA = AccessLogContext.class.getName() + ".REQ";
	public static final String RES_DATA = AccessLogContext.class.getName() + ".RES";
	public static final String BLOCKED  = AccessLogContext.class.getName() + ".BLOCKED";

	/** 접속기록 전용 결과 코드: 메뉴 권한 없는 화면 URL을 호출해서 차단됨 (화면에는 -111로 응답) */
	public static final int RSLT_BLOCKED = -403;

	private AccessLogContext() {
	}

	/** NxRequest가 요청 XML을 읽은 직후 호출 */
	public static void request(HttpServletRequest request, NxPlatformData data) {
		request.setAttribute(REQ_DATA, data);
	}

	/** AuthInterceptor가 권한 없음으로 막았을 때 호출 → 접속기록에 -403으로 남김 (점검 대상) */
	public static void blocked(HttpServletRequest request) {
		request.setAttribute(BLOCKED, Boolean.TRUE);
	}

	/**
	 * 넥사크로 형식으로 응답하지 않는 요청(파일 다운로드)의 결과를 남긴다.
	 * code 0 = 성공, 음수 = 오류 (NxErrorCode와 같은 의미), cnt = 내려준 파일 수
	 */
	public static void result(int code, int cnt) {
		NxPlatformData pd = new NxPlatformData();
		pd.setVariable(cg.cmmn.nexacro.NxErrorCode.ERROR_CODE, String.valueOf(code));
		if (cnt > 0) {
			cg.cmmn.nexacro.NxDataset ds = new cg.cmmn.nexacro.NxDataset("dsFile");
			for (int i = 0; i < cnt; i++) {
				ds.addRow(cg.cmmn.nexacro.NxRowType.NORMAL);
			}
			pd.addDataset(ds);
		}
		response(pd);
	}

	/** NxResponse가 응답을 쓰기 직전 호출 (성공·오류 모두). 요청 스레드가 아니면(배치 등) 아무것도 안 함 */
	public static void response(NxPlatformData data) {
		RequestAttributes ra = RequestContextHolder.getRequestAttributes();
		if (ra != null) {
			ra.setAttribute(RES_DATA, data, RequestAttributes.SCOPE_REQUEST);
		}
	}
}
