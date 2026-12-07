package com.example.syndicateloan.loan.web;

/**
 * UC-018 A3、A5、A6: 取り消しの確定。
 *
 * @param version step 2 で受け取ったドローダウンのバージョン
 */
public record DrawdownCancellationRequest(int version) {
}
