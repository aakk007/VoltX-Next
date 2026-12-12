package voltx.next.model.task.friend;

import voltx.next.hook.ApplicationHook;

/** 社交关系 RPC：删除好友（bizType=2）。 */
public final class FriendManageRpcCall {

    private FriendManageRpcCall() {
    }

    public static String handleFriendship(String targetUserId, String alipayAccount) {
        String args = "[{\"alipayAccount\":\"" + alipayAccount
                + "\",\"bizType\":\"2\",\"targetUserId\":\"" + targetUserId + "\"}]";
        return ApplicationHook.requestString("alipay.mobile.relation.handleFriendship", args);
    }
}
