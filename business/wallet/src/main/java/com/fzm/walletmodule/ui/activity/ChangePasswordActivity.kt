package com.fzm.walletmodule.ui.activity

import android.annotation.SuppressLint
import android.os.Bundle
import android.text.SpannableString
import android.text.Spanned
import android.text.TextUtils
import android.text.style.AbsoluteSizeSpan
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.View.OnTouchListener
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.RelativeLayout
import com.alibaba.android.arouter.facade.annotation.Autowired
import com.alibaba.android.arouter.facade.annotation.Route
import com.alibaba.android.arouter.launcher.ARouter
import com.fzm.wallet.sdk.RouterPath
import com.fzm.walletmodule.R
import com.fzm.wallet.sdk.db.entity.Coin
import com.fzm.wallet.sdk.db.entity.PWallet
import com.fzm.walletmodule.event.UpdatePasswordEvent
import com.fzm.walletmodule.listener.SoftKeyBoardListener
import com.fzm.walletmodule.ui.base.BaseActivity
import com.fzm.walletmodule.utils.AppUtils
import com.fzm.wallet.sdk.utils.GoWallet
import com.fzm.walletmodule.utils.ToastUtils
import com.fzm.walletmodule.utils.isFastClick
import kotlinx.android.synthetic.main.activity_change_password.*
import org.greenrobot.eventbus.EventBus
import org.jetbrains.anko.doAsync
import org.litepal.LitePal
import org.litepal.LitePal.find
import walletapi.Walletapi

/**
 * 修改密码页面
 */
@Route(path = RouterPath.WALLET_CHANGE_PASSWORD)
class ChangePasswordActivity : BaseActivity() {
    @JvmField
    @Autowired(name = PWallet.PWALLET_ID)
    var walletid: Long = 0
    private var viewHeight = 0
    private var mPasswordHash: String? = null
    private var mPWallet: PWallet? = null
    var goChecked = false
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_change_password)
        ARouter.getInstance().inject(this)
        btn_sure.viewTreeObserver.addOnPreDrawListener {
            viewHeight = btn_sure.height
            true
        }
        title = getString(R.string.change_password)
        initKeyBoardListener()
        initIntent()
        initView()
        initListener()
    }

    override fun initIntent() {
        mPWallet = find(PWallet::class.java, walletid)
        mPasswordHash = mPWallet?.password
    }

    override fun initView() {
        setHintSize(et_old_password, getString(R.string.my_change_password_old), 15)
        setHintSize(et_new_password, getString(R.string.my_change_password_new), 15)
        setHintSize(et_password_again, getString(R.string.my_change_password_again), 15)
    }

    private fun setHintSize(editText: EditText, hint: String, size: Int) {
        val spannableString = SpannableString(hint)
        val absoluteSizeSpan = AbsoluteSizeSpan(size, true)
        spannableString.setSpan(
            absoluteSizeSpan,
            0,
            spannableString.length,
            Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
        )
        editText.hint = SpannableString(spannableString)
    }

    private fun changePassword() {
        val oldPassword: String = et_old_password.text.toString().trim { it <= ' ' }
        val newPassword: String = et_new_password.text.toString().trim { it <= ' ' }
        val passwordAgain: String = et_password_again.text.toString().trim { it <= ' ' }
        if (checked(oldPassword, newPassword, passwordAgain)) {
            showLoading()
            doAsync {
                if (!TextUtils.isEmpty(oldPassword)) {
                    if (!GoWallet.checkPasswd(oldPassword, mPasswordHash!!)) {
                        runOnUiThread {
                            dismiss()
                            ToastUtils.show(this@ChangePasswordActivity, getString(R.string.my_change_password_wrong), Gravity.CENTER)
                        }
                        return@doAsync
                    }
                }
                val pWallet = PWallet()
                val encPasswd = GoWallet.encPasswd(newPassword)!!
                val passwdHash = GoWallet.passwdHash(encPasswd)
                //同时更改助记词的加密
                val bOldPassword = GoWallet.encPasswd(oldPassword)!!
                val mnem = GoWallet.decMenm(bOldPassword, mPWallet!!.mnem)
                val encMenm = GoWallet.encMenm(encPasswd, mnem)

                // [SECURITY] 私钥钱包(TYPE_PRI_KEY)/找回钱包(TYPE_RECOVER)的 Coin.privkey 也是用旧密码加密的，
                // 必须一起重加密：否则改密后新密码解不开私钥（资金锁死），而旧密码反而永久有效（改密不吊销旧凭据）。
                // 助记词钱包的 Coin.privkey 为空，会自动跳过。
                val coins = LitePal.where("pwallet_id = ?", walletid.toString())
                    .find(Coin::class.java, true)
                val reEncrypted = arrayListOf<Coin>()
                for (coin in coins) {
                    if (TextUtils.isEmpty(coin.encPrivkey)) {
                        continue
                    }
                    val plainKey = coin.getPrivkey(oldPassword)
                    if (TextUtils.isEmpty(plainKey)) {
                        runOnUiThread {
                            dismiss()
                            ToastUtils.show(
                                this@ChangePasswordActivity,
                                getString(R.string.my_change_password_wrong),
                                Gravity.CENTER
                            )
                        }
                        return@doAsync
                    }
                    coin.setPrivkey(
                        Walletapi.byteTohex(
                            Walletapi.encKey(encPasswd, Walletapi.hexTobyte(plainKey))
                        )
                    )
                    reEncrypted.add(coin)
                }

                // 指纹支付的缓存值是"旧密码"密文，改密后不可用，必须作废并要求重新开启
                val fingerWasOpen = mPWallet!!.fingerState == PWallet.OPEN
                if (fingerWasOpen) {
                    pWallet.fingerPassword = ""
                    pWallet.fingerState = PWallet.CLOSE
                }

                pWallet.password = passwdHash
                pWallet.mnem = encMenm

                // 一次性提交：密码校验值 + 助记词密文 + 全部私钥密文
                try {
                    val db = LitePal.getDatabase()
                    db.beginTransaction()
                    try {
                        pWallet.update(walletid)
                        reEncrypted.forEach { it.save() }
                        db.setTransactionSuccessful()
                    } finally {
                        db.endTransaction()
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                    runOnUiThread {
                        dismiss()
                        ToastUtils.show(
                            this@ChangePasswordActivity,
                            getString(R.string.change_password_failed),
                            Gravity.CENTER
                        )
                    }
                    return@doAsync
                }

                runOnUiThread {
                    dismiss()
                    ToastUtils.show(this@ChangePasswordActivity, getString(R.string.my_change_password_success), Gravity.CENTER)
                    if (fingerWasOpen) {
                        ToastUtils.show(this@ChangePasswordActivity, getString(R.string.finger_pay_invalid_after_pwd_change), Gravity.CENTER)
                    }
                    Coin.mPriv = ""
                    EventBus.getDefault().post(UpdatePasswordEvent())
                    finish()
                }
            }
        }

    }

    private fun checked(oldPassword: String, newPassword: String, passwordAgain: String): Boolean {
        if (TextUtils.isEmpty(oldPassword)) {
            tv_wrong.visibility = View.VISIBLE
            return false
        } else {
            tv_wrong.visibility = View.INVISIBLE
        }
        if (TextUtils.isEmpty(newPassword) || !AppUtils.ispassWord(newPassword)) {
            tv_number_and_letter.setTextColor(resources.getColor(R.color.red_common))
            return false
        } else {
            tv_number_and_letter.setTextColor(resources.getColor(R.color.gray_99))
        }
        if (oldPassword == newPassword) {
            tv_same.visibility = View.VISIBLE
            tv_different.visibility = View.INVISIBLE
            return false
        }
        if (TextUtils.isEmpty(passwordAgain) || !AppUtils.ispassWord(passwordAgain) || newPassword != passwordAgain) {
            tv_different.visibility = View.VISIBLE
            tv_same.visibility = View.INVISIBLE
            return false
        } else {
            tv_different.visibility = View.INVISIBLE
        }
        return true
    }


    override fun initListener() {
        btn_sure.setOnClickListener {
            if (isFastClick()){
                return@setOnClickListener
            }
            changePassword()
        }
    }

    //-----------------------------------按钮置于键盘上方处理----------------------------------------
    private fun initKeyBoardListener() {
        SoftKeyBoardListener.setListener(
            this,
            object : SoftKeyBoardListener.OnSoftKeyBoardChangeListener {
                override fun keyBoardShow(height: Int) {
                    showkeyBoard(height)
                    btn_sure.visibility = View.GONE
                }

                override fun keyBoardHide(height: Int) {
                    mLayoutBtn?.visibility = View.GONE
                    btn_sure.visibility = View.VISIBLE
                }
            })

    }


    private var mLayoutBtn: View? = null

    private fun showkeyBoard(height: Int) {
        if (mLayoutBtn == null) {
            mLayoutBtn =
                LayoutInflater.from(this@ChangePasswordActivity).inflate(R.layout.layout_btn, null)
            val btnCreate: Button = mLayoutBtn!!.findViewById(R.id.btn_create)
            btnCreate.text = getString(R.string.ok)
            val layoutParams = RelativeLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            layoutParams.addRule(RelativeLayout.ALIGN_PARENT_BOTTOM)
            btnCreate.setOnClickListener { changePassword() }
            rl_root.addView(mLayoutBtn, layoutParams)
        } else {
            mLayoutBtn!!.visibility = View.VISIBLE
        }
        if (currentLocation != null) {
            val screenHeight = window.decorView.height
            val delta: Int =
                screenHeight - (currentLocation!!.get(1) + currentView!!.height) - height - viewHeight
            if (delta < 0) {
                sv_root.post(Runnable { sv_root.scrollBy(0, viewHeight) })
            }
        }
    }


    var currentLocation: IntArray? = null
    var currentView: View? = null
    private val mEtPasswordLocation = IntArray(2)
    private val mEtPasswordAgainLocation = IntArray(2)

    @SuppressLint("ClickableViewAccessibility")
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        et_new_password.getLocationOnScreen(mEtPasswordLocation)
        et_password_again.getLocationOnScreen(mEtPasswordAgainLocation)
        et_new_password.setOnTouchListener(OnTouchListener { v, event ->
            currentLocation = mEtPasswordLocation
            currentView = et_new_password
            false
        })
        et_password_again.setOnTouchListener(OnTouchListener { v, event ->
            currentLocation = mEtPasswordAgainLocation
            currentView = et_password_again
            false
        })
    }
}