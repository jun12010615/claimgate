/**
*  ClaimGate 공통 라이브러리
*  @FileName    Combo.js
*  @Creator     강준일
*  @CreateDate  2026.12.11
*  @Desction    공통코드 / 콤보
************** 소스 수정 이력 ***************************************************
*  date                 Modifier                Description
*******************************************************************************
*  2026.12.11           강준일                   최초 정의
*******************************************************************************
*/
var pForm = nexacro.Form.prototype;

/**
 * @class 공통코드 일괄 조회 <br>
 * 한 번의 호출로 여러 코드그룹을 받아 각 데이터셋에 나눠 담는다. <br>
 * 추가 조건은 서버에 SQL 조각으로 보내지 않고 클라이언트 filter 식으로 처리 (SQL 인젝션 방지)
 * @param {String}  strSvcId     - 서비스 ID (보통 "LOAD")
 * @param {Array}   arrParamData - [ [대상DS, 코드그룹, 옵션("":없음, "T":전체, "S":선택), 필터식], ... ]
 * @param {String}  [callBackFnc]
 * @param {Boolean} [isAsync]
 * @example
 * var arrParamData = [
 *      ["dsSangtaeCbo" , "SG010", "T", ""]
 *     ,["dsYuhyeongCbo", "SG020", "S", ""]
 * ];
 * this.gfnComCodBasic2("LOAD", arrParamData, "fnCallback", true);
 */
pForm.gfnComCodBasic2 = function(strSvcId, arrParamData, callBackFnc, isAsync)
{
	if (!this.objects["dsComCodeTmp"]) {
		var objDs = new Dataset("dsComCodeTmp");
		this.addChild("dsComCodeTmp", objDs);
	}

	var arrGroup = [];
	for (var i = 0; i < arrParamData.length; i++) {
		if (arrGroup.indexOf(arrParamData[i][1]) < 0) arrGroup.push(arrParamData[i][1]);
	}

	this.fv_comCodParam    = arrParamData;
	this.fv_comCodCallback = this.gfnNvl(callBackFnc, "fnCallback");

	var strArg = " GROUP_CDS=" + nexacro.wrapQuote(arrGroup.join(","));
	this.gfnTransaction(strSvcId, "/com/com/selectComCode.do", "", "dsComCodeTmp=dsResult",
	                    strArg, "gfnComCodCallback", isAsync);
};

/* 공통코드 내부 콜백: 대상 데이터셋에 분배 후 화면 콜백 호출 */
pForm.gfnComCodCallback = function(strSvcID, nErrorCode, strErrorMag)
{
	if (nErrorCode == 0) {
		var objTmp   = this.objects["dsComCodeTmp"];
		var arrParam = this.fv_comCodParam;

		for (var i = 0; i < arrParam.length; i++) {
			var objTarget = this.objects[arrParam[i][0]];
			if (!objTarget) { trace("Error : 데이터셋 없음 - " + arrParam[i][0]); continue; }

			var sFilter = "GROUP_CD=='" + arrParam[i][1] + "'";
			if (!this.gfnIsNull(arrParam[i][3])) sFilter += " && (" + arrParam[i][3] + ")";

			objTmp.filter(sFilter);
			objTarget.copyData(objTmp, true);    // 필터된 행만 복사
			objTmp.filter("");

			this.gfnComboSet(arrParam[i][0], arrParam[i][2], "COM_CD", "CD_NM");
		}
	}

	if (this[this.fv_comCodCallback]) {
		this.lookupFunc(this.fv_comCodCallback).call(strSvcID, nErrorCode, strErrorMag);
	}
};

/**
 * @class 콤보 데이터 맨 위에 "전체" / "선택" 행 추가
 * @param {String} dsName
 * @param {String} sOption  - "T" 전체 / "S" 선택 / "" 없음
 * @param {String} sCodeCol
 * @param {String} sNameCol
 */
pForm.gfnComboSet = function(dsName, sOption, sCodeCol, sNameCol)
{
	var objDs = this.objects[dsName];
	if (!objDs || this.gfnIsNull(sOption)) return;

	var sText = (sOption == "T") ? "전체" : (sOption == "S") ? "선택" : "";
	if (sText == "") return;

	objDs.set_enableevent(false);
	objDs.insertRow(0);
	objDs.setColumn(0, sCodeCol, "");
	objDs.setColumn(0, sNameCol, sText);
	objDs.set_enableevent(true);
};
