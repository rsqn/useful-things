package tech.rsqn.useful.things.kmshelper;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider;
import software.amazon.awssdk.core.SdkBytes;
import software.amazon.awssdk.services.kms.KmsClient;
import software.amazon.awssdk.services.kms.model.AliasListEntry;
import software.amazon.awssdk.services.kms.model.DataKeySpec;
import software.amazon.awssdk.services.kms.model.DecryptRequest;
import software.amazon.awssdk.services.kms.model.DecryptResponse;
import software.amazon.awssdk.services.kms.model.EncryptRequest;
import software.amazon.awssdk.services.kms.model.EncryptResponse;
import software.amazon.awssdk.services.kms.model.GenerateDataKeyRequest;
import software.amazon.awssdk.services.kms.model.GenerateDataKeyResponse;
import software.amazon.awssdk.services.kms.model.GenerateRandomRequest;
import software.amazon.awssdk.services.kms.model.KeyListEntry;

import java.util.List;

public class KMSCMKClientHelperImpl implements KMSCMKClientHelper {

    public static final String ALIAS = "alias/";
    public static final String ARN = "arn:";
    private static Logger LOG = LoggerFactory.getLogger(KMSCMKClientHelperImpl.class);

    protected KmsClient kmsClient;

    @Override
    public byte[] encrypt(String kmsCMKArnAliasOrId, byte[] plainText) {

        EncryptRequest request = EncryptRequest.builder()
                .keyId(retrieveKeyArnFromArnOrAlias(kmsCMKArnAliasOrId))
                .plaintext(SdkBytes.fromByteArray(plainText))
                .build();
        EncryptResponse result = kmsClient().encrypt(request);

        return result.ciphertextBlob().asByteArray();
    }

    @Override
    public byte[] decrypt(byte[] cryptText) {
        DecryptRequest request = DecryptRequest.builder()
                .ciphertextBlob(SdkBytes.fromByteArray(cryptText))
                .build();
        DecryptResponse result = kmsClient().decrypt(request);
        return result.plaintext().asByteArray();
    }


    @Override
    public GenerateDataKeyResponse generateDataKey(String kmsCMKArnAliasOrId) {
        GenerateDataKeyRequest request = GenerateDataKeyRequest.builder()
                .keyId(retrieveKeyArnFromArnOrAlias(kmsCMKArnAliasOrId))
                .keySpec(DataKeySpec.AES_256)
                .build();
        return kmsClient().generateDataKey(request);
    }

    @Override
    public List<AliasListEntry> listAliases() {
        return kmsClient().listAliases().aliases();
    }

    public String retrieveKeyArnFromArnOrAlias(String keyArnOrAlias) {
        String keyId = "";
        if (keyArnOrAlias.startsWith(ARN)) {
            keyId = keyArnOrAlias;
            LOG.info("Using key ARN:" + keyId);
        } else if (!keyArnOrAlias.startsWith(ALIAS)) {
            for (AliasListEntry aliasEntry : listAliases()) {
                if (aliasEntry.aliasName().equals(keyArnOrAlias)) {
                    keyId = aliasEntry.targetKeyId();
                    break;
                }
            }
            if (keyId.isEmpty()) {
                LOG.warn("keyId is empty for keyAlias:" + keyArnOrAlias);
            } else {
                LOG.info("Using keyid:" + keyId + " for key alias:" + keyArnOrAlias);
            }
        }
        keyId = keyArnOrAlias;
        LOG.info("Using keyid:" + keyId);
        return keyId;
    }

    public byte[] generateRandom(int noBytes) {
        GenerateRandomRequest request = GenerateRandomRequest.builder()
                .numberOfBytes(noBytes)
                .build();
        return kmsClient().generateRandom(request).plaintext().asByteArray();
    }


    public KMSCMKClientHelperImpl() {
    }

    public void setKmsClient(KmsClient kmsClient) {
        this.kmsClient = kmsClient;
    }


    public KmsClient kmsClient() {
        if (kmsClient == null) {
            kmsClient = KmsClient.builder()
                    .credentialsProvider(DefaultCredentialsProvider.create())
                    .build();
            LOG.info("kmsClient initialised:");
            for (KeyListEntry key : kmsClient.listKeys().keys()) {
                LOG.debug("kmsClient key: {}", key.toString());
            }
        }
        return kmsClient;
    }

}
