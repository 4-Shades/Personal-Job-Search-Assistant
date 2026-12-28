/**
 * JDBC repositories over the vault, and one transaction per use case (SRS-89). The only
 * package allowed to call the domain's {@code restore} methods ({@code ArchitectureTest}).
 */
package jobassistant.infra.persistence;
