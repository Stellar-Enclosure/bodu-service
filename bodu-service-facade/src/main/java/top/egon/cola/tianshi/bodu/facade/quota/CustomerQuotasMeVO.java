package top.egon.cola.tianshi.bodu.facade.quota;

import java.util.List;

public record CustomerQuotasMeVO(
        List<QuotaWalletVO> wallets,
        List<QuotaLedgerVO> ledger
) {
}
