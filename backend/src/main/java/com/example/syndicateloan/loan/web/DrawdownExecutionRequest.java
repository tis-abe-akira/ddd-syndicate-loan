package com.example.syndicateloan.loan.web;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * UC-018 step 3: 実行の確定。step 2 で示した内容が、その後に変わっていないことを確かめる(A7)。
 *
 * @param version     step 2 で受け取ったドローダウンのバージョン
 * @param loanVersion step 2 で受け取ったローンのバージョン。ローンがなかったなら null
 */
public record DrawdownExecutionRequest(int version, @Schema(types = {"integer", "null"}) Integer loanVersion) {
}
