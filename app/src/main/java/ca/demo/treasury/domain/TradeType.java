package ca.demo.treasury.domain;

/** Supported money-market instruments. */
public enum TradeType {
    /** Treasury bill: a discount security issued by the government. */
    T_BILL,
    /** Repurchase agreement: sale of securities with an agreement to buy them back. */
    REPO
}
