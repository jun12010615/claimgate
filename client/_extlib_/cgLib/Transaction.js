/**
*  ClaimGate 공통 라이브러리
*  @FileName    Transaction.js
*  @Creator     강준일
*  @CreateDate  2026.12.11
*  @Desction    서비스 호출 / 공통 콜백
************** 소스 수정 이력 ***************************************************
*  date                 Modifier                Description
*******************************************************************************
*  2026.12.11           강준일                   최초 정의
*******************************************************************************
*
*  서버 ErrorCode 규약 (서버 NxErrorCode와 맞춤)
*     0      정상
*    -1      서버 오류 → 서버가 "오류번호"를 포함한 안내문을 보냄 (원문은 서버 로그)
*   -111     업무 오류 → 서버 메시지 그대로 표시
*   -9009    세션 만료 → 로그인 화면 (화면 콜백 호출 안 함)
*/
var pForm = nexacro.Form.prototype;

/**
 * @class 서비스 호출 공통함수
 * @param {String}  strSvcId     - 서비스 ID (콜백에서 구분)
 * @param {String}  strSvcUrl    - "/sg01_001_t/selectMain.do"
 * @param {String}  [inData]     - "서버ID=클라DS[:U|:A] ..." 공백 구분
 * @param {String}  [outData]    - "클라DS=서버ID ..." 공백 구분
 * @param {String}  [strArg]     - " KEY=" + nexacro.wrapQuote(값) ...
 * @param {String}  [callBackFnc]- 콜백 함수명 (기본 fnCallback)
 * @param {Boolean} [isAsync]    - true/false 외의 값이면 true(비동기)
 * @example
 * this.gfnTransaction("SAVE_MAIN", "/sg01_001_t/saveMain.do", "dsMain=dsMain:U", "", "", "fnCallback");
 */
pForm.gfnTransaction = function(strSvcId, strSvcUrl, inData, outData, strArg, callBackFnc, isAsync)
{
	if (this.gfnIsNull(strSvcId) || this.gfnIsNull(strSvcUrl)) {
		trace("Error : gfnTransaction() 인자 부족 (strSvcId, strSvcUrl)");
		return false;
	}
	if (this.gfnIsNull(callBackFnc)) callBackFnc = "fnCallback";
	if ((isAsync !== true) && (isAsync !== false)) isAsync = true;

	// 1. 메뉴 정보를 먼저 구한다 (인자 문자열을 만들기 전에 → 감사 컬럼 PGM_ID 누락 방지)
	var oMenu  = nexacro.getApplication().gvCurMenu || {};

	// 2. svcID: 서비스ID·콜백·시작시각을 JSON으로 담아 공통 콜백에 전달
	var objSvcID = {
		  svcId     : strSvcId
		, svcUrl    : strSvcUrl
		, callback  : callBackFnc
		, isAsync   : isAsync
		, startTime : new Date().getTime()
	};

	// 3. 공통 인자 (사용자 식별값은 보내지 않는다: 서버가 세션으로 판단)
	var sArgs  = " PGM_ID="  + nexacro.wrapQuote(this.gfnNvl(oMenu.PGM_ID, ""));
	    sArgs += " MENU_ID=" + nexacro.wrapQuote(this.gfnNvl(oMenu.MENU_ID, ""));
	if (!this.gfnIsNull(strArg)) sArgs += " " + strArg;

	// 4. 호출 (svcurl:: prefix = TypeDefinition 서버 주소)
	var strServiceUrl = "svcurl::" + strSvcUrl.replace(/^\//, "");

	this.transaction( JSON.stringify(objSvcID)    // 1. svcID
					, strServiceUrl               // 2. URL
					, this.gfnNvl(inData,  "")    // 3. inDataset
					, this.gfnNvl(outData, "")    // 4. outDataset
					, sArgs                       // 5. arguments
					, "gfnCallback"               // 6. 공통 콜백
					, isAsync                     // 7. 비동기 여부
					, 0                           // 8. nDataType 0: XML (서버 코덱이 XML 처리)
					, false);                     // 9. 압축
};

/**
 * @class 공통 단일 리스트 조회 (결과: 서버 dsResult → 화면 dsName)
 * @example
 * this.gfnSelectList("SELECT_SAJEONGSA", "/com/com/selectList.do", "dsSajeongsa", " SQL_ID=" + nexacro.wrapQuote("PopMapper.selectSajeongsa"));
 */
pForm.gfnSelectList = function(strSvcId, strSvcUrl, dsName, strArg, callBackFnc, isAsync)
{
	this.gfnTransaction(strSvcId, strSvcUrl, "", dsName + "=dsResult", strArg, callBackFnc, isAsync);
};

/**
 * @class 공통 콜백: 에러 공통 처리 → 실행 로그 → 화면 콜백
 */
pForm.gfnCallback = function(svcID, errorCode, errorMsg)
{
	var objSvcID = JSON.parse(svcID);
	var nElapse  = (new Date().getTime() - objSvcID.startTime) / 1000;
	trace("[gfnCallback] " + objSvcID.svcId + " " + objSvcID.svcUrl
	    + " errorCode=" + errorCode + " elapse=" + nElapse + "s" + (errorCode != 0 ? " msg=" + errorMsg : ""));

	// 1. 에러 공통 처리
	if (errorCode != 0) {
		switch (errorCode) {
			case -9009:    // 세션 만료: 화면 콜백 호출하지 않음
				this.gfnAlertMsg(this.gfnNvl(errorMsg, "세션이 만료되었습니다. 다시 로그인하세요."));
				this.gfnGoLogin();
				return;

			case -1:
				// 서버가 만든 안내문(오류번호 포함)이면 그대로, 아니면 통신 실패 (원문은 trace에만)
				if (String(errorMsg).indexOf("오류번호") >= 0) {
					this.gfnAlertMsg(errorMsg);
				} else {
					this.gfnAlertMsg("서버와 통신하지 못했습니다.\n서버 실행 여부를 확인하세요.");
				}
				break;

			default:       // -111 업무 오류: 서버가 사용자용으로 만든 메시지
				this.gfnAlertMsg(errorMsg);
				break;
		}
	}

	// 2. 화면 콜백 (넥사크로 lookupFunc().call은 첫 인자도 일반 파라미터로 전달)
	if (this[objSvcID.callback]) {
		this.lookupFunc(objSvcID.callback).call(objSvcID.svcId, errorCode, errorMsg);
	} else {
		trace("Error : 콜백 함수 없음 - " + objSvcID.callback);
	}
};
