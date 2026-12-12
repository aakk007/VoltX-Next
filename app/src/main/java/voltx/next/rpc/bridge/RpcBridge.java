package voltx.next.rpc.bridge;

import voltx.next.entity.RpcEntity;

public interface RpcBridge {

    RpcVersion getVersion();

    void load() throws Exception;

    void unload();

    String requestString(RpcEntity rpcEntity, int tryCount, int retryInterval);

    default String requestString(RpcEntity rpcEntity) {
        return requestString(rpcEntity, 3, -1);
    }

    default String requestString(String method, String data) {
        return requestString(method, data, 3, -1);
    }

    default String requestString(String method, String data, String relation) {
        return requestString(method, data, relation, 3, -1);
    }

    /*default String requestString(String method, String data, String relation, Long time) {
        return requestString(method, data, relation, time, 3, -1);
    }*/

    default String requestString(String method, String data, int tryCount, int retryInterval) {
        return requestString(new RpcEntity(method, data), tryCount, retryInterval);
    }

    default String requestString(String method, String data, String relation, int tryCount, int retryInterval) {
        return requestString(new RpcEntity(method, data, relation), tryCount, retryInterval);
    }

    /*default String requestString(String method, String data, String relation, Long time, int tryCount, int retryInterval) {
        return requestString(new RpcEntity(method, data, relation, time), tryCount, retryInterval);
    }*/

    RpcEntity requestObject(RpcEntity rpcEntity, int tryCount, int retryInterval);

    /**
     * 原样信封发送（不做字段加工），用于复现手点抓包的真实请求；桥接不支持时返回 null。
     *
     * @param method       RPC 方法名
     * @param envelopeJson 完整信封 JSON
     * @return 响应字符串，不支持时返回 null
     */
    default String requestRawEnvelope(String method, String envelopeJson) {
        return null;
    }

    default RpcEntity requestObject(RpcEntity rpcEntity) {
        return requestObject(rpcEntity, 3, -1);
    }

    default RpcEntity requestObject(String method, String data) {
        return requestObject(method, data, 3, -1);
    }

    default RpcEntity requestObject(String method, String data, String relation) {
        return requestObject(method, data, relation, 3, -1);
    }

    /*default RpcEntity requestObject(String method, String data, String relation, Long time) {
        return requestObject(method, data, relation, time, 3, -1);
    }*/

    default RpcEntity requestObject(String method, String data, int tryCount, int retryInterval) {
        return requestObject(new RpcEntity(method, data), tryCount, retryInterval);
    }

    default RpcEntity requestObject(String method, String data, String relation, int tryCount, int retryInterval) {
        return requestObject(new RpcEntity(method, data, relation), tryCount, retryInterval);
    }

    /*default RpcEntity requestObject(String method, String data, String relation, Long time, int tryCount, int retryInterval) {
        return requestObject(new RpcEntity(method, data, relation, time), tryCount, retryInterval);
    }*/

}
