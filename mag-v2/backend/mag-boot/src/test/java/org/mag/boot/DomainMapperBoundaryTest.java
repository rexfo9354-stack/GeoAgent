package org.mag.boot;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

/**
 * S0：设备 / 空间 Mapper 只允许本域引用。跨域读走 QueryService。
 */
@AnalyzeClasses(packages = "org.mag", importOptions = ImportOption.DoNotIncludeTests.class)
class DomainMapperBoundaryTest {

    @ArchTest
    static final ArchRule deviceMappersStayInDeviceModule =
        noClasses()
            .that().resideOutsideOfPackage("org.mag.device..")
            .should().dependOnClassesThat().resideInAPackage("org.mag.device.mapper..");

    @ArchTest
    static final ArchRule spatialMappersStayInSpatialModule =
        noClasses()
            .that().resideOutsideOfPackage("org.mag.spatial..")
            .should().dependOnClassesThat().resideInAPackage("org.mag.spatial.mapper..");

    @ArchTest
    static final ArchRule spatialDoesNotTouchIdentityMappers =
        noClasses()
            .that().resideInAPackage("org.mag.spatial..")
            .should().dependOnClassesThat().resideInAPackage("org.mag.system.mapper..");

    @ArchTest
    static final ArchRule alarmMappersStayInAlarmModule =
        noClasses()
            .that().resideOutsideOfPackage("org.mag.alarm..")
            .should().dependOnClassesThat().haveFullyQualifiedName("org.mag.domain.mapper.MagAlarmMapper");

    @ArchTest
    static final ArchRule auditMappersStayInAlarmModule =
        noClasses()
            .that().resideOutsideOfPackage("org.mag.alarm..")
            .should().dependOnClassesThat().haveFullyQualifiedName("org.mag.domain.mapper.MagAuditLogMapper");
}
