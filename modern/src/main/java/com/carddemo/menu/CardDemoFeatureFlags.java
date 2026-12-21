package com.carddemo.menu;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Feature flags gating optional CardDemo modules (Wave 4: DB2 transaction types,
 * IMS+DB2+MQ pending authorizations) from the Main and Admin menus.
 */
@Component
@ConfigurationProperties(prefix = "carddemo.features")
public class CardDemoFeatureFlags {

    private boolean authorizationModuleEnabled = false;
    private boolean db2TransactionTypeModuleEnabled = false;

    public boolean isAuthorizationModuleEnabled() {
        return authorizationModuleEnabled;
    }

    public void setAuthorizationModuleEnabled(boolean authorizationModuleEnabled) {
        this.authorizationModuleEnabled = authorizationModuleEnabled;
    }

    public boolean isDb2TransactionTypeModuleEnabled() {
        return db2TransactionTypeModuleEnabled;
    }

    public void setDb2TransactionTypeModuleEnabled(boolean db2TransactionTypeModuleEnabled) {
        this.db2TransactionTypeModuleEnabled = db2TransactionTypeModuleEnabled;
    }
}
