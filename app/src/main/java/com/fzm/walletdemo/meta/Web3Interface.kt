package com.fzm.walletdemo.meta

import android.util.Log
import android.webkit.JavascriptInterface
import android.webkit.WebView
import com.fzm.walletdemo.ui.activity.DappActivity
import org.json.JSONObject


class Web3Interface(
    val activity: DappActivity,
    val webView: WebView,
    val web3InterfaceListener: Web3InterfaceListener
) {

    @JavascriptInterface
    fun callNative(jsonPayload: String) {
        Log.v("Web3Interface", "jsonPayload == $jsonPayload")
        //注意：addJavascriptInterface 的回调运行在 WebView 的 JavaBridge 线程，
        //这里切回主线程再处理，弹窗等 UI 操作必须在主线程执行
        webView.post {
            try {
                val payload = JSONObject(jsonPayload)
                val method = payload.getString("method")
                val id = payload.getString("id")
                val params = payload.getJSONArray("params")

                // sendToJs 注意要加外部引号 "\"$chainId\""
                when (method) {
                    "eth_requestAccounts", "eth_accounts" -> {
                        web3InterfaceListener.ethAccounts(id)
                    }

                    "eth_coinbase" -> {
                        //部分旧DApp（如部分游戏）会调用eth_coinbase获取当前账户
                        web3InterfaceListener.ethCoinbase(id)
                    }

                    "eth_chainId" -> {
                        web3InterfaceListener.ethChainId(id)
                    }

                    "net_version" -> {
                        web3InterfaceListener.netVersion(id)
                    }

                    "personal_sign" -> {
                        // params[0] 是消息内容, params[1] 是地址
                        web3InterfaceListener.personalSign(id, params)
                    }

                    "eth_signTypedData_v4" -> {
                        web3InterfaceListener.ethSignTypedDataV4(id, params)
                    }

                    "eth_sendTransaction" -> {
                        web3InterfaceListener.ethSendTransaction(id, params)
                    }

                    "wallet_switchEthereumChain" -> {
                        web3InterfaceListener.walletSwitchEthereumChain(id, params)
                    }

                    "wallet_addEthereumChain" -> {
                        web3InterfaceListener.walletAddEthereumChain(id, params)
                    }

                    "eth_getTransactionReceipt" -> {
                        web3InterfaceListener.ethGetTransactionReceipt(id, params)
                    }

                    "eth_call", "eth_estimateGas", "eth_getTransactionCount", "eth_gasPrice",
                    "eth_blockNumber", "eth_getBalance", "eth_getBlockByNumber" -> {
                        // 这些属于静默查询方法，不需要用户弹窗确认，直接转发给 RPC 节点
                        web3InterfaceListener.handleReadRpcCall(id, method, params.toString())
                    }

                    else -> {
                        //未显式支持的方法统一当作只读请求转发给 RPC 节点，
                        //避免 DApp 因个别方法不支持而连接失败
                        Log.v("Web3Interface", "forward rpc: $method")
                        web3InterfaceListener.handleReadRpcCall(id, method, params.toString())
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }
}
