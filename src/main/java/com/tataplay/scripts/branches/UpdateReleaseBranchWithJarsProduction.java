package com.tataplay.scripts.branches;

import com.tataplay.scripts.branches.enums.Environment;
import org.apache.commons.lang3.StringUtils;
import org.springframework.util.CollectionUtils;

import java.io.*;
import java.util.*;
import java.util.regex.Matcher;
import java.util.stream.Collectors;

public class UpdateReleaseBranchWithJarsProduction {
    private static final Map<String, String> jars = new HashMap<>();
    private static final List<String> dependencies = new ArrayList<>();
    private static final Set<Application> impactedApplications = new HashSet<>();
    private static final Environment environment = Environment.PRODUCTION;
    private static final String RELEASE_BRANCH_NAME = "release-08-12-2099-E";
    private static final List<String> applicationsToConsider = null;
    private static final Map<String, List<String>> prohibitedApplicationsToUpdate = Map.of("androidStick-thirdParty",
            List.of("rest-api"), "common-event-domains", Arrays.asList("event-listener", "event-processor"),
            "tatasky-sms-connector", List.of("cms-ui"), "mm-domains", List.of("clean-up-utility"));

    static {
//        jars.put("cache", "13.6.6");
//        jars.put("cache-v2", "14.2.6");
//        jars.put("homescreen-db-util", "10.4.28");
//        jars.put("homescreen-db-util-v2", "11.4.8");
//        jars.put("subscriber-db-util", "7.9.21");
//        jars.put("subscriber-db-util-v2", "8.3.30");
//        jars.put("common-constants", "14.23.7");
//        jars.put("common-constants-v2", "15.3.9");
//        jars.put("common-pojo", "16.9.20");
//        jars.put("common-pojo-v2", "17.2.19");
        jars.put("common-sql-domains", "14.11.42");
        jars.put("common-sql-domains-v2", "15.4.15");
//        jars.put("mm-domains", "8.5.3");
//        jars.put("mm-domains-v2", "10.1.5");
//        jars.put("third-party-utils", "2.8.0");
//        jars.put("third-party-utils-v2", "3.1.1");
//        jars.put("content-db-util", "8.7.8");
//        jars.put("content-db-util-v2", "9.1.4");
//        jars.put("transaction-logger", "4.7.9");
//        jars.put("transaction-logger-v2", "5.0.9");
//        jars.put("pubnub-router-client", "1.5.4");
//        jars.put("pubnub-router-client-v2", "2.0.7");
//        jars.put("common-db-tsf", "2.5.4");
//        jars.put("common-db-tsf-v2", "4.1.8");
//        jars.put("tatasky-sms-connector", "8.7.9");
//        jars.put("tatasky-sms-connector-v2", "9.0.4");
//        jars.put("module-config", "5.0.7");
//        jars.put("module-config-v2", "6.0.2");
//        jars.put("common-event-domains", "1.9.9");
//        jars.put("common-event-domains-v2", "2.0.6");
//        jars.put("tatasky-connector-comviva", "2.1.5");
//        jars.put("partner-db-entities", "0.2.1");
//        jars.put("cache-manager", "1.5.1-UAT-SNAPSHOT");
//        jars.put("androidStick-thirdParty", "4.3.4-UAT-SNAPSHOT");
//        jars.put("search-client", "1.0.3-UAT-SNAPSHOT");
//        jars.put("content-cache-utils", "5.4.2");
//        jars.put("homescreen-cache-utils", "5.5.9");
//        jars.put("tatasky-connector-comviva", "2.0.3");
//        jars.put("search-utils", "3.2.1");
//        jars.put("swagger-java-client-customer", "2.0.1");
        dependencies.addAll(jars.keySet());
    }

    public static void main(String... args) throws Exception {
        Map<String, Map<String, List<Application>>> dependencyTree = TataPlayUtil.fetchLatestDependencyMap(environment, applicationsToConsider);

        List<Application> applicationList = getApplicationsList(dependencyTree);

        for (String uniqueService : getUniqueServices(applicationList)) {
            System.out.println("Fetching latest code of: " + uniqueService);
            createReleaseBranch(uniqueService);
        }
        for (Application application : applicationList.stream().sorted(Comparator.comparing(Application::getApplicationName)).collect(Collectors.toList())) {
            System.out.println("Updated latest jar in : " + application.getApplicationName());
            updateWithNewJarVersions(application);
        }
        printPushCodeCommands();
        printUpdateInformation();
    }

    private static void printPushCodeCommands() throws IOException {
        Map<String, List<Application>> applicationMap = new HashMap<>();
        for (Application application : impactedApplications) {
            String parentApplication = application.getParentService();
            List<Application> applications = applicationMap.get(parentApplication);
            if (CollectionUtils.isEmpty(applications)) {
                applications = new ArrayList<>();
            }
            applications.add(application);
            applicationMap.put(parentApplication, applications);

        }
        for (String parentApplication : applicationMap.keySet()) {
            pushReleaseBranch(parentApplication, applicationMap.get(parentApplication));
        }
    }

    private static void pushReleaseBranch(String parentApplication, List<Application> applications) {
        File project = new File(TataPlayUtil.PROJECT_BASE_DIRECTORY + parentApplication);
        System.out.println("cd " + project.getAbsolutePath());
        System.out.println("git reset HEAD");
        if (!CollectionUtils.isEmpty(applications)) {
            if (applications.size() == 1) {
                System.out.println("git add build.gradle");
            } else {
                for (Application application : applications) {
                    System.out.println("git add " + getApplicationNameForGitAdd(application) + "/build.gradle");
                }
            }
        }

        System.out.println("git commit -m '" + RELEASE_BRANCH_NAME + ": Updated dependencies version'");
        System.out.println("git push origin " + RELEASE_BRANCH_NAME);

    }

    private static String getApplicationNameForGitAdd(Application application) {
        if (application == null) {
            return null;
        }

        String applicationName = application.getApplicationName();
        String parentService = application.getParentService();

        if (StringUtils.equals(parentService, applicationName)) {
            return applicationName;
        }

        return StringUtils.removeStart(applicationName, parentService + "/");
    }

    /**
     * Prints information about services updated
     */
    private static void printUpdateInformation() {
        String startText = jars.size() == 1 ? "Updated following jar " : "Updated following jars ";
        startText += "[" + getJarsName() + "]";
        System.out.println(startText + " in " + RELEASE_BRANCH_NAME + " branch for following:");
        List<String> jars = impactedApplications.stream().filter(applications -> applications.getType().equals("Jar")).map(Application::getParentService).collect(Collectors.toList());
        List<String> services = impactedApplications.stream().filter(applications -> applications.getType().equals("Service")).map(Application::getApplicationName).collect(Collectors.toList());
        if (!CollectionUtils.isEmpty(services)) {
            System.out.println("\nservices: " + services);
        }
        if (!CollectionUtils.isEmpty(jars)) {
            System.out.println("\njars: " + jars);
            System.out.println("\n* It's recommended to create a new version of these jars as well and get that updated in applications");
        }
    }

    private static String getJarsName() {
        String[] texts = new String[jars.size()];
        int counter = 0;
        for (String jar : jars.keySet()) {
            texts[counter++] = String.join(":", jar, jars.get(jar));
        }
        return String.join(", ", texts);
    }

    private static List<String> getUniqueServices(List<Application> applications) {
        if (!CollectionUtils.isEmpty(applications)) {
            Set<String> uniqueServices = new HashSet<>();
            applications.forEach(application -> uniqueServices.add(application.getParentService()));
            return new ArrayList<>(uniqueServices).stream().sorted().collect(Collectors.toList());
        }
        return Collections.emptyList();
    }

    private static List<Application> getApplicationsList(Map<String, Map<String, List<Application>>> dependencyTree) {
        Set<Application> applications = new HashSet<>();
        for (String dependencyJar : jars.keySet()) {
            Map<String, List<Application>> applicationVersionMap = dependencyTree.get(dependencyJar);
            if (applicationVersionMap != null) {
                for (String version : applicationVersionMap.keySet()) {
                    List<Application> applicationList = applicationVersionMap.get(version);
                    applications.addAll(applicationList);
                }
            }

        }
        return applications.stream().sorted(Comparator.comparing(Application::getParentService)).collect(Collectors.toList());
    }

    private static void createReleaseBranch(String uniqueApplication) throws IOException {
        File project = new File(TataPlayUtil.PROJECT_BASE_DIRECTORY + uniqueApplication);
        printResults(Runtime.getRuntime().exec("git fetch", null, project));
        printResults(Runtime.getRuntime().exec("git checkout " + RELEASE_BRANCH_NAME, null, project));
        printResults(Runtime.getRuntime().exec("git checkout -b " + RELEASE_BRANCH_NAME, null, project));
        printResults(Runtime.getRuntime().exec("git pull origin " + RELEASE_BRANCH_NAME, null, project));
    }

//    private static void pushReleaseBranch(Application projectName) throws IOException {
//        File project = new File(TataPlayUtil.PROJECT_BASE_DIRECTORY + projectName.getParentService());
//        printResults(Runtime.getRuntime().exec("git add build.gradle", null, project));
//        System.out.println("cd " + project.getAbsolutePath());
//        System.out.println("git reset HEAD");
//        System.out.println("git add build.gradle");
//        System.out.println("git commit -m '" + RELEASE_BRANCH_NAME + ": Updated dependencies version'");
//        System.out.println("git push origin " + RELEASE_BRANCH_NAME);
//    }

//    private static void pushReleaseBranch(Map<String, List<Application>> applicationMap) throws IOException {
//        for (String parentApplication : applicationMap.keySet()) {
//            List<Application> applications = applicationMap.get(parentApplication);
//            File project = new File(TataPlayUtil.PROJECT_BASE_DIRECTORY + applications.get(0).getParentService());
//            System.out.println("cd " + project.getAbsolutePath());
//            System.out.println("git reset HEAD");
//            for (Application application : applications) {
//                if (applications.size() > 1) {
//                    File subProject = new File(TataPlayUtil.PROJECT_BASE_DIRECTORY + application.getApplicationName());
//                    System.out.println("cd " + subProject.getAbsolutePath());
//                }
//                System.out.println("git add build.gradle");
//            }
//            System.out.println("git commit -m '" + RELEASE_BRANCH_NAME + ": Updated dependencies version'");
//            System.out.println("git push origin " + RELEASE_BRANCH_NAME);
//        }
//    }
//
//    private static Map<String, List<Application>> getApplicationMap() {
//        Map<String, List<Application>> applicationMap = new HashMap<>();
//        for (Application application : impactedApplications) {
//            String parentApplication = application.getParentService();
//            List<Application> applications = applicationMap.get(parentApplication);
//            if (Objects.isNull(applications)) {
//                applications = new ArrayList<>();
//            }
//            applications.add(application);
//            applicationMap.put(parentApplication, applications);
//        }
//        return applicationMap;
//    }
//
//    private String getReleaseBranchName(Application projectName, Environment environment) {
//        if (StringUtils.equals("ta-worker", projectName.getApplicationName())) {
//            return Util.getBranchName(projectName, environment);
//        } else {
//            return RELEASE_BRANCH_NAME;
//        }
//    }

    public static void printResults(Process process) throws IOException {
        BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()));
        String line;
        while ((line = reader.readLine()) != null) {
            System.out.println(line);
        }
    }

    private static void updateWithNewJarVersions(Application application) throws IOException {
        File buildDotGradleFile = new File(TataPlayUtil.PROJECT_BASE_DIRECTORY + application.getApplicationName() + "/build.gradle");
        String applicationName = application.getApplicationName();
        Scanner buildScanner = new Scanner(buildDotGradleFile);
        StringBuilder buildDotGradleFileContent = new StringBuilder();
        while (buildScanner.hasNext()) {
            String text = buildScanner.nextLine();
            boolean contentUpdated = false;
            Matcher matcher = TataPlayUtil.pattern_most_used.matcher(text);
            if (matcher.find()) {
                String initialPart = matcher.group(1);
                String dependencyProvider = matcher.group(2);
                String dependencyName = matcher.group(3);
                String currentDependencyVersion = matcher.group(4);
                String remainingPart = matcher.group(5);
                String newDependencyVersion = jars.get(dependencyName);
                boolean skipUpdate = prohibitedApplicationsToUpdate.containsKey(dependencyName) && prohibitedApplicationsToUpdate.get(dependencyName).contains(applicationName);
                if (!skipUpdate && dependencyProvider.equals(TataPlayUtil.videoReadyGroup) && dependencies.contains(dependencyName) && !StringUtils.equals(newDependencyVersion, currentDependencyVersion)) {
                    String newText = initialPart + "group: '" + TataPlayUtil.videoReadyGroup + "', name: '" + dependencyName + "', version: '" + newDependencyVersion + "'" + StringUtils.defaultString(remainingPart);
                    buildDotGradleFileContent.append(newText).append("\n");
                    contentUpdated = true;
                    impactedApplications.add(application);
                }
            }

            matcher = TataPlayUtil.pattern_less_used.matcher(text);
            if (matcher.find()) {
                String initialPart = matcher.group(1);
                String dependencyProvider = matcher.group(2);
                String dependencyName = matcher.group(3);
                String currentDependencyVersion = matcher.group(4);
                String remainingPart = matcher.group(5);
                String newDependencyVersion = jars.get(dependencyName);
                boolean skipUpdate = prohibitedApplicationsToUpdate.containsKey(dependencyName) && prohibitedApplicationsToUpdate.get(dependencyName).contains(applicationName);
                if (!skipUpdate && dependencyProvider.equals(TataPlayUtil.videoReadyGroup) && dependencies.contains(dependencyName) && !StringUtils.equals(newDependencyVersion, currentDependencyVersion)) {
                    String newText = initialPart + "group: '" + TataPlayUtil.videoReadyGroup + "', name: '" + dependencyName + "', version: '" + newDependencyVersion + "'" + StringUtils.defaultString(remainingPart);
                    buildDotGradleFileContent.append(newText).append("\n");
                    contentUpdated = true;
                    impactedApplications.add(application);
                }
            }
            if (!contentUpdated) {
                buildDotGradleFileContent.append(text).append("\n");
            }
        }
        buildScanner.close();

        try (BufferedWriter bufferedWriter = new BufferedWriter(new FileWriter(buildDotGradleFile))) {
            bufferedWriter.write(buildDotGradleFileContent.toString());
        }
    }
}
