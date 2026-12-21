package com.carddemo.seed;

public record SeedLoadSummary(
        int userSecurity,
        int customers,
        int accounts,
        int cards,
        int cardXref,
        int transactionTypes,
        int transactionCategories,
        int disclosureGroups,
        int transactionCategoryBalances,
        int transactions
) {
}
