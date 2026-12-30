package com.baidaidai.nativesend.core.notification

// 独立接收审批频道，不受文件保存完成提醒开关影响。
const val INCOMING_TRANSFER_NOTIFICATION_CHANNEL_ID = "incoming_transfers"

// 审批操作的内部广播约定，必须携带当前待确认请求的标识。
const val ACCEPT_INCOMING_TRANSFER_ACTION = "com.baidaidai.nativesend.ACCEPT_INCOMING_TRANSFER"
const val REJECT_INCOMING_TRANSFER_ACTION = "com.baidaidai.nativesend.REJECT_INCOMING_TRANSFER"
const val INCOMING_TRANSFER_REQUEST_ID_EXTRA = "incoming_transfer_request_id"

/** 文件保存完成通知和系统频道设置入口共用的频道标识。 */
const val RECEIVE_NOTIFICATION_CHANNEL_ID = "received_files"
