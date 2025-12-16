package com.example.humanactivityrec.ui.home

import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.lifecycle.ViewModelProvider
import com.example.humanactivityrec.ActivityRecognitionViewModel
import com.example.humanactivityrec.ModelValidator
import com.example.humanactivityrec.R
import com.example.humanactivityrec.databinding.FragmentHomeBinding
import com.example.humanactivityrec.network.NetworkConfigValidator
import com.example.humanactivityrec.network.NetworkTestHelper

class HomeFragment : Fragment() {

    private var _binding: FragmentHomeBinding? = null
    private val binding get() = _binding!!

    private lateinit var recognitionViewModel: ActivityRecognitionViewModel
    private lateinit var networkValidator: NetworkConfigValidator
    private lateinit var networkTestHelper: NetworkTestHelper

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentHomeBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        Log.d("HomeFragment", "onViewCreated开始")

        try {
            // 首先验证模型文件
            Log.d("HomeFragment", "开始验证模型文件...")
            validateModels()
            Log.d("HomeFragment", "模型验证完成")
            
            // 初始化ViewModel
            Log.d("HomeFragment", "初始化ViewModel...")
            recognitionViewModel = ViewModelProvider(this).get(ActivityRecognitionViewModel::class.java)
            Log.d("HomeFragment", "ViewModel初始化成功")
            
            Log.d("HomeFragment", "初始化管理器...")
            recognitionViewModel.initializeManagers(requireContext())
            Log.d("HomeFragment", "管理器初始化成功")
            
            // 初始化网络调试工具
            networkValidator = NetworkConfigValidator(requireContext())
            networkTestHelper = NetworkTestHelper(requireContext())
            Log.d("HomeFragment", "网络调试工具初始化成功")
            
        } catch (e: Exception) {
            Log.e("HomeFragment", "初始化失败: ${e.message}", e)
            showError("初始化失败: ${e.message}")
            return
        }

        setupUI()
        observeViewModel()
        Log.d("HomeFragment", "onViewCreated完成")
    }

    private fun setupUI() {
        // 控制按钮点击事件
        binding.controlButton.setOnClickListener {
            toggleRecognition()
        }
        
        // 网络调试按钮点击事件
        binding.debugNetworkButton.setOnClickListener {
            runNetworkDiagnostics()
        }
    }

    private fun observeViewModel() {
        // 观察识别状态
        recognitionViewModel.recognitionState.observe(viewLifecycleOwner) { result ->
            updateRecognitionUI(result)
        }

        // 观察服务运行状态
        recognitionViewModel.isServiceRunning.observe(viewLifecycleOwner) { isRunning ->
            updateServiceUI(isRunning)
        }

        // 观察错误信息
        recognitionViewModel.errorMessage.observe(viewLifecycleOwner) { error ->
            if (!error.isNullOrEmpty()) {
                showError(error)
            }
        }
    }

    private fun updateRecognitionUI(result: ActivityRecognitionViewModel.RecognitionResult) {
        Log.d("HomeFragment", "更新识别UI: 活动=${result.activity}, 置信度=${result.confidence}")
        
        // 更新当前活动
        binding.currentActivityText.text = result.activity
        
        // 更新置信度
        val confidencePercent = (result.confidence * 100).toInt()
        binding.confidenceText.text = "置信度: $confidencePercent%"
        
        // 更新活动图标
        val iconRes = recognitionViewModel.getActivityIcon(result.activity)
        binding.activityIcon.setImageResource(iconRes)
        
        // 更新图标颜色
        val colorRes = recognitionViewModel.getActivityColor(result.activity)
        binding.activityIcon.setColorFilter(colorRes)
        
        // 更新数据信息 - 这里应该显示实际的缓冲区状态
        // TODO: 从ViewModel获取实际的缓冲区大小
        binding.dataInfoText.text = "数据缓冲区: 120/120 (识别中)"
    }

    private fun updateServiceUI(isRunning: Boolean) {
        // 更新状态指示器
        val statusIndicator = if (isRunning) {
            "●"
        } else {
            "○"
        }
        binding.statusIndicator.text = statusIndicator
        
        val statusColor = if (isRunning) {
            android.graphics.Color.GREEN
        } else {
            android.graphics.Color.RED
        }
        binding.statusIndicator.setTextColor(statusColor)
        
        // 更新服务状态文字
        binding.serviceStatusText.text = if (isRunning) {
            "识别服务运行中"
        } else {
            "识别服务已停止"
        }
        
        // 更新按钮文字
        binding.controlButton.text = if (isRunning) {
            "停止识别"
        } else {
            "开始识别"
        }
        
        // 更新按钮样式
        binding.controlButton.setBackgroundColor(
            if (isRunning) {
                android.graphics.Color.RED
            } else {
                android.graphics.Color.GREEN
            }
        )
    }

    private fun toggleRecognition() {
        val isRunning = recognitionViewModel.isServiceRunning.value ?: false
        
        if (isRunning) {
            // 停止识别
            recognitionViewModel.stopRecognition()
            Toast.makeText(context, "识别服务已停止", Toast.LENGTH_SHORT).show()
        } else {
            // 开始识别
            try {
                recognitionViewModel.startRecognition()
                Toast.makeText(context, "识别服务已启动", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Toast.makeText(context, "启动失败: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun validateModels() {
        Log.d("HomeFragment", "验证预训练模型...")
        val pretrainResult = ModelValidator.validateModel(requireContext(), "mobile_pretrain_model.pt")
        Log.d("HomeFragment", "预训练模型验证结果: ${pretrainResult.message}")
        
        if (!pretrainResult.isValid) {
            throw RuntimeException("预训练模型验证失败: ${pretrainResult.message}")
        }
        
        Log.d("HomeFragment", "验证分类器模型...")
        val classifierResult = ModelValidator.validateModel(requireContext(), "mobile_classifier_model.pt")
        Log.d("HomeFragment", "分类器模型验证结果: ${classifierResult.message}")
        
        if (!classifierResult.isValid) {
            throw RuntimeException("分类器模型验证失败: ${classifierResult.message}")
        }
        
        Log.d("HomeFragment", "所有模型验证通过")
    }

    private fun showError(error: String) {
        binding.errorText.text = error
        binding.errorText.visibility = View.VISIBLE
        
        // 3秒后隐藏错误信息
        binding.errorText.postDelayed({
            binding.errorText.visibility = View.GONE
        }, 3000)
    }
    
    /**
     * 运行网络诊断
     */
    private fun runNetworkDiagnostics() {
        Log.d("HomeFragment", "开始运行网络诊断...")
        
        // 显示诊断开始信息
        Toast.makeText(context, "开始网络诊断，请查看日志", Toast.LENGTH_SHORT).show()
        showError("正在运行网络诊断...")
        
        // 运行配置验证
        networkValidator.validateConfiguration()
        
        // 运行网络测试
        networkTestHelper.runNetworkTest()
        
        // 发送测试数据
        networkTestHelper.sendTestData()
        
        // 打印诊断报告
        networkValidator.printDiagnosticReport()
        
        // 显示诊断完成信息
        binding.errorText.postDelayed({
            showError("网络诊断完成，请查看Logcat日志")
        }, 2000)
        
        Log.d("HomeFragment", "网络诊断完成")
        Log.d("HomeFragment", "请查看以下日志标签:")
        Log.d("HomeFragment", "- NetworkConfigValidator: 配置验证")
        Log.d("HomeFragment", "- NetworkTestHelper: 网络测试")
        Log.d("HomeFragment", "- NetworkService: 网络请求")
    }

    override fun onDestroyView() {
        super.onDestroyView()
        // 确保停止识别服务
        recognitionViewModel.stopRecognition()
        _binding = null
    }
}