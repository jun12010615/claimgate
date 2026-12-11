package cg.cmmn.nexacro;

import cg.cmmn.log.AccessLogContext;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import javax.servlet.http.HttpServletResponse;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import cg.cmmn.exception.BizException;

/**
 * <pre>
 * @title   넥사크로 응답 래퍼
 * @desc    NxResponse nxRes = new NxResponse();
 *          nxRes.setDataSet(list, "dsResult");
 *          nxRes.sendPlatformData(response);
 *          ...
 *          catch (Exception e) { nxRes.sendException(response, e); }
 * </pre>
 *
 * 에러 처리 원칙
 * <ul>
 *   <li>BizException → 메시지 그대로 (-111)</li>
 *   <li>그 외 → "서버 오류 (오류번호: xxxxxxxx)" (-1). 원문·스택은 같은 오류번호로 서버 로그에만.
 *       사용자가 오류번호를 알려 주면 운영자가 로그에서 바로 찾을 수 있음</li>
 * </ul>
 */
public class NxResponse {

	private static final Logger LOGGER = LoggerFactory.getLogger(NxResponse.class);

	private final NxPlatformData data = new NxPlatformData();

	public NxResponse setVariable(String id, String value) {
		data.setVariable(id, value);
		return this;
	}

	/**
	 * 조회 결과(List&lt;Map&gt;)를 Dataset으로 추가.
	 * 컬럼은 모든 행의 키 합집합(첫 등장 순서), 타입은 처음 만난 null 아닌 값 기준.
	 * "_"로 시작하는 키와 session은 내보내지 않는다.
	 */
	public NxResponse setDataSet(List<?> list, String id) {
		NxDataset ds = new NxDataset(id);
		Map<String, String> colTypes = new LinkedHashMap<>();

		for (Object o : list) {
			if (!(o instanceof Map)) {
				continue;
			}
			for (Map.Entry<?, ?> e : ((Map<?, ?>) o).entrySet()) {
				String key = String.valueOf(e.getKey());
				if (key.startsWith("_") || NxRequest.SESSION_KEY.equals(key)) {
					continue;
				}
				if (e.getValue() != null && colTypes.get(key) == null) {
					colTypes.put(key, NxXmlWriter.typeOf(e.getValue()));
				} else {
					colTypes.putIfAbsent(key, null);
				}
			}
		}
		Set<String> keys = new LinkedHashSet<>(colTypes.keySet());
		for (String key : keys) {
			String type = colTypes.get(key);
			ds.addColumn(new NxColumn(key, type == null ? "STRING" : type, 0));
		}
		for (Object o : list) {
			if (!(o instanceof Map)) {
				continue;
			}
			NxDataset.Row row = ds.addRow(NxRowType.NORMAL);
			Map<?, ?> m = (Map<?, ?>) o;
			for (String key : keys) {
				row.set(key, m.get(key));
			}
		}
		data.addDataset(ds);
		return this;
	}

	public void sendPlatformData(HttpServletResponse response) throws IOException {
		data.setVariable(NxErrorCode.ERROR_CODE, String.valueOf(NxErrorCode.OK));
		data.setVariable(NxErrorCode.ERROR_MSG, "SUCC");
		write(response, data);
	}

	public void sendException(HttpServletResponse response, Exception e) throws IOException {
		if (e instanceof BizException) {
			BizException be = (BizException) e;
			LOGGER.info("업무예외: {}", be.getMessage());
			sendError(response, be.getCode(), be.getMessage());
			return;
		}
		String errorId = UUID.randomUUID().toString().substring(0, 8);
		if (e instanceof NxProtocolException) {
			LOGGER.warn("[{}] 요청 형식 오류", errorId, e);
			sendError(response, NxErrorCode.SYSTEM_ERROR, "요청 형식이 올바르지 않습니다. (오류번호: " + errorId + ")");
			return;
		}
		LOGGER.error("[{}] 서버 오류", errorId, e);
		sendError(response, NxErrorCode.SYSTEM_ERROR, "서버 오류가 발생했습니다. (오류번호: " + errorId + ")");
	}

	/** 데이터 없이 에러코드만 보냄 (인터셉터 등) */
	public static void sendError(HttpServletResponse response, int code, String msg) throws IOException {
		NxPlatformData err = new NxPlatformData();
		err.setVariable(NxErrorCode.ERROR_CODE, String.valueOf(code));
		err.setVariable(NxErrorCode.ERROR_MSG, msg);
		write(response, err);
	}

	private static void write(HttpServletResponse response, NxPlatformData pd) throws IOException {
		AccessLogContext.response(pd);   // 접속기록용 (결과 코드·건수·정보주체)
		response.setStatus(HttpServletResponse.SC_OK);   // 넥사크로는 HTTP 200 + ErrorCode로 판단
		response.setContentType("text/xml; charset=UTF-8");
		response.setHeader("Cache-Control", "no-store");
		NxXmlWriter.write(pd, response.getOutputStream());
	}
}
