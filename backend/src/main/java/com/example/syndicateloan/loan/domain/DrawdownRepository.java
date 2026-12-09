package com.example.syndicateloan.loan.domain;

import java.util.List;
import java.util.Optional;

/** ドローダウンとその拠出のポート。 */
public interface DrawdownRepository {

    /** ファシリティの依頼中のドローダウン(UC-016 BR-007: 多くても一つ)。 */
    Optional<Drawdown> findRequestedByFacilityId(long facilityId);

    /**
     * ドローダウンと、参加金融機関ごとの拠出(未回答)を記録し、id を付けて返す。
     *
     * @throws com.example.syndicateloan.shared.ConcurrentChangeException 別の操作が、同じファシリティの依頼中の
     *                                                                   ドローダウンを先に記録したとき
     */
    Drawdown insert(Drawdown drawdown);

    /** UC-017 step 1: 参加金融機関に届いた、ドローダウンへの拠出の依頼。新しいドローダウンから。 */
    List<ContributionRequest> findContributionRequests(long organizationId);

    /** UC-017 step 2: ドローダウンへの、参加金融機関への拠出の依頼。ドローダウンがないか、依頼がなければ空。 */
    Optional<ContributionRequest> findContributionRequest(long drawdownId, long organizationId);

    /**
     * UC-017 step 5、BR-003: {@link #findContributionRequest} と同じ。トランザクションが終わるまで、ドローダウンの状態と
     * その拠出を、ほかの操作に変えさせない。
     */
    Optional<ContributionRequest> lockContributionRequest(long drawdownId, long organizationId);

    /** UC-017: 拠出の回答、確定した拠出額、回答の稟議を書き換える。依頼額と版は変えない。 */
    void updateContribution(DrawdownContribution contribution);

    /**
     * UC-017 BR-003: 拠出の回答を確定する。確定した拠出額はドローダウンの配分なので、ドローダウンのバージョンも
     * 上げる(UC-018 A7: 実行の画面を見た後の確定を見分ける)。{@link #lockContributionRequest} の後に呼ぶ。
     */
    void confirmContribution(DrawdownContribution contribution);

    /** UC-018 step 1、2: ドローダウンと、各参加金融機関の拠出と回答。ドローダウンがなければ空。 */
    Optional<DrawdownAnswers> findAnswers(long drawdownId);

    /**
     * UC-018 step 4〜7: {@link #findAnswers} と同じ。トランザクションが終わるまで、ドローダウンとその拠出を、ほかの
     * 操作(回答の確定を含む)に変えさせない。
     */
    Optional<DrawdownAnswers> lockAnswers(long drawdownId);

    /**
     * UC-018 step 7、A3、A5、A6: ドローダウンの状態(と実行した日時)を書き換え、バージョンを上げる。
     *
     * @throws com.example.syndicateloan.shared.ConcurrentChangeException 読んだ後に、別の操作がドローダウンを変えたとき
     */
    void updateStatus(DrawdownAnswers drawdown);

    /**
     * UC-018 A2 step 4: 依頼額を変えた参加金融機関の拠出(依頼額、版、未回答に戻した回答)を書き換え、ドローダウンの
     * バージョンを上げる。
     *
     * @param drawdown 読んだときのドローダウン
     * @param changed  依頼額を変えた参加金融機関の拠出
     * @throws com.example.syndicateloan.shared.ConcurrentChangeException 読んだ後に、別の操作がドローダウンを変えたとき
     */
    void respecify(DrawdownAnswers drawdown, List<DrawdownContribution> changed);

    /** UC-018 step 6: ドローダウンの返済予定表を記録する。 */
    void insertSchedule(long drawdownId, RepaymentSchedule schedule);

    /** UC-018 step 8: ドローダウンの返済予定表。まだなければ空の予定表。 */
    RepaymentSchedule findSchedule(long drawdownId);
}
