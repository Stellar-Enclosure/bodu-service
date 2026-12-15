package top.egon.cola.tianshi.bodu.domain.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import top.egon.cola.tianshi.bodu.common.BoduBizException;
import top.egon.cola.tianshi.bodu.common.BoduConstants;

import java.time.Duration;
import java.time.Instant;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class QuotaWallet {

    private Long id;
    private long tenantId;
    private long customerId;
    private String appCode;
    private String quotaCode;
    private long periodicBalance;
    private long periodicGrantAmount;
    private Instant periodResetAt;
    private long permanentBalance;
    private long totalConsumed;
    private int version;
    private Instant updatedAt;

    public record DeductionOutcome(
            long periodicDeducted,
            long permanentDeducted,
            long periodicDelta,
            long permanentDelta,
            long periodicAfter,
            long permanentAfter
    ) {
    }

    public long totalAvailable() {
        return periodicBalance + permanentBalance;
    }

    public boolean isPeriodResetDue(Instant now) {
        return periodResetAt == null || !now.isBefore(periodResetAt);
    }

    public long applyPeriodReset(Instant now, long targetPeriodicGrant) {
        long grant = Math.max(0L, targetPeriodicGrant);
        long delta = grant - this.periodicBalance;
        this.periodicBalance = grant;
        this.periodicGrantAmount = grant;
        this.periodResetAt = now.plus(Duration.ofDays(BoduConstants.DEFAULT_PERIOD_DAYS));
        this.updatedAt = now;
        return delta;
    }

    public long upgradePeriodicFloor(long newMonthlyCredits, Instant now) {
        long target = Math.max(0L, newMonthlyCredits);
        this.periodicGrantAmount = Math.max(this.periodicGrantAmount, target);
        if (this.periodicBalance < target) {
            long delta = target - this.periodicBalance;
            this.periodicBalance = target;
            this.updatedAt = now;
            return delta;
        }
        this.updatedAt = now;
        return 0L;
    }

    public DeductionOutcome deductDualBucket(long amount, Instant now) {
        if (amount <= 0L) {
            throw BoduBizException.badRequest("INVALID_AMOUNT", "扣减数量必须大于 0", "Deduction amount must be positive");
        }
        long available = totalAvailable();
        if (available < amount) {
            throw BoduBizException.insufficientQuota(available, amount);
        }
        long fromPeriodic = Math.min(this.periodicBalance, amount);
        long fromPermanent = amount - fromPeriodic;
        this.periodicBalance -= fromPeriodic;
        this.permanentBalance -= fromPermanent;
        this.totalConsumed += amount;
        this.updatedAt = now;
        return new DeductionOutcome(
                fromPeriodic,
                fromPermanent,
                -fromPeriodic,
                -fromPermanent,
                this.periodicBalance,
                this.permanentBalance
        );
    }

    public void credit(long amount, boolean periodicBucket, Instant now) {
        if (amount <= 0L) {
            throw BoduBizException.badRequest("INVALID_AMOUNT", "发放数量必须大于 0", "Credit amount must be positive");
        }
        if (periodicBucket) {
            this.periodicBalance += amount;
        } else {
            this.permanentBalance += amount;
        }
        this.updatedAt = now;
    }

    public void refundToPermanent(long amount, Instant now) {
        if (amount <= 0L) {
            throw BoduBizException.badRequest("INVALID_AMOUNT", "退回数量必须大于 0", "Refund amount must be positive");
        }
        this.permanentBalance += amount;
        this.totalConsumed = Math.max(0L, this.totalConsumed - amount);
        this.updatedAt = now;
    }
}
