package tech.rsqn.useful.things.systems;

import com.google.common.collect.Iterables;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.InitializingBean;
import software.amazon.awssdk.services.ssm.SsmClient;
import software.amazon.awssdk.services.ssm.model.GetParametersRequest;
import software.amazon.awssdk.services.ssm.model.GetParametersResponse;
import software.amazon.awssdk.services.ssm.model.Parameter;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Resolves configuration from AWS Systems Manager Parameter Store.
 * <p>
 * API break in 1.0.103: {@link SsmClient} (SDK v2) replaces
 * {@code AWSSimpleSystemsManagementClient}.
 */
public class AWSSystemsManagerPropertiesProvider implements InitializingBean {
    private Logger log = LoggerFactory.getLogger(AWSSystemsManagerPropertiesProvider.class);

    private SsmClient ssmClient;

    private String parameterPrefix;

    private boolean logParameterValues = false;

    private Map<String, String> allProperties = new HashMap<>();
    private Map<String, String> defaultProperties = new HashMap<>();
    private List<String> resolvedProperties = new ArrayList<>();

    public void setDefaultProperties(Map<String, String> defaultProperties) {
        this.defaultProperties = defaultProperties;
    }

    private List<String> names = new ArrayList<>();

    public AWSSystemsManagerPropertiesProvider() {
        parameterPrefix = "";
    }


    public void setLogParameterValues(boolean logParameterValues) {
        this.logParameterValues = logParameterValues;
    }

    public void setParameterPrefix(String parameterPrefix) {
        this.parameterPrefix = parameterPrefix;
    }

    public SsmClient getSsmClient() {
        return ssmClient;
    }

    public void setSsmClient(SsmClient ssmClient) {
        this.ssmClient = ssmClient;
    }

    public List<String> getNames() {
        return names;
    }

    public void setNames(List<String> names) {
        this.names = names;
    }

    public void resolveAllParameters() {

        List<String> allNames = new ArrayList<>();

        for (String name : names) {
            allNames.add(name);
            if (StringUtils.isNotEmpty(parameterPrefix)) {
                name = parameterPrefix + name;
                allNames.add(name);
            }
        }

        Iterable<List<String>> partitions = Iterables.partition(allNames, 10);

        for (List<String> partition : partitions) {
            List<String> filtered = partition.stream()
                    .filter(k -> {
                        if (k.startsWith("aws.")) {
                            log.warn("Will not try to resolve unprefixed key (" + k + ") - AWS does not allow this");
                            return false;
                        }
                        return true;
                    }).collect(Collectors.toList());

            GetParametersRequest request = GetParametersRequest.builder()
                    .names(filtered)
                    .withDecryption(true)
                    .build();

            GetParametersResponse result = ssmClient.getParameters(request);

            for (Parameter parameter : result.parameters()) {
                String n = parameter.name();
                String v = parameter.value();

                if (StringUtils.isNotEmpty(parameterPrefix)) {
                    if (n.startsWith(parameterPrefix)) {
                        log.info("removing environment prefix " + parameterPrefix + " from parameter name " + n);
                        n = n.substring(parameterPrefix.length());
                    }
                }

                String logValue = "########";
                if (logParameterValues) {
                    logValue = v;
                }

                log.info("Parameter (" + n + ") = (" + logValue + ") in spring context ");
                allProperties.put(n, v);
            }
        }
    }


    //todo - ensure prefixe parameter takes precedence
    private String forceResolve(String key) {
        GetParametersRequest request;

        if (key.startsWith("aws.")) {
            log.warn("Will not try to resolve unprefixed key (" + key + ") - AWS does not allow this");
            if (StringUtils.isNotEmpty(parameterPrefix)) {
                request = GetParametersRequest.builder()
                        .names(parameterPrefix + key)
                        .withDecryption(true)
                        .build();
            } else {
                return null;
            }
        } else {
            request = GetParametersRequest.builder()
                    .names(parameterPrefix + key, key)
                    .withDecryption(true)
                    .build();
        }

        GetParametersResponse result = ssmClient.getParameters(request);

        for (Parameter parameter : result.parameters()) {
            return parameter.value();
        }
        return null;
    }

    public String resolve(String key) {
        String v = allProperties.get(key);

        if (v == null && !resolvedProperties.contains(key)) {
            v = forceResolve(key);
            if (v != null) {
                allProperties.put(key, v);
            }
            resolvedProperties.add(key);
        }

        if (StringUtils.isEmpty(v)) {
            v = defaultProperties.get(key);
            if (StringUtils.isEmpty(v)) {
                log.info("Parameter resolving (" + key + ") - no value or default present ");
            } else {
                log.info("Parameter (" + key + ") - default used ");
            }
        } else {
            log.info("Parameter resolved (" + key + ") present ? " + StringUtils.isNotEmpty(v));
        }

        if (StringUtils.isNotEmpty(v) && v.startsWith("${")) {
            log.info("Parameter null for (" + key + ") as it appears to be an unresolved placeholder");
            v = null;
        } else {
            log.info("Parameter (" + key + ") passed placeholder filter");

        }

        return v;
    }

    public String resolve(String key, String _default) {
        String v = allProperties.get(key);

        if (StringUtils.isEmpty(v)) {
            v = _default;
            log.info("Resolving parameter (" + key + ") - default used ");

        } else {
            log.info("Resolving parameter (" + key + ") present ? " + StringUtils.isNotEmpty(v));
        }

        return v;
    }


    @Override
    public void afterPropertiesSet() throws Exception {
        resolveAllParameters();
    }

}
