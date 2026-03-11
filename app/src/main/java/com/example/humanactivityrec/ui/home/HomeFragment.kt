package com.example.humanactivityrec.ui.home

import android.content.res.ColorStateList
import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.ViewModelProvider
import com.example.humanactivityrec.ActivityLabelMapper
import com.example.humanactivityrec.ActivityRecognitionViewModel
import com.example.humanactivityrec.ModelValidator
import com.example.humanactivityrec.R
import com.example.humanactivityrec.SensorDataManager
import com.example.humanactivityrec.databinding.FragmentHomeBinding

class HomeFragment : Fragment() {

    private var _binding: FragmentHomeBinding? = null
    private val binding get() = _binding!!

    private lateinit var recognitionViewModel: ActivityRecognitionViewModel
    private var latestResult: ActivityRecognitionViewModel.RecognitionResult? = null
    private var lastInferenceCount = 0

    private val hideErrorRunnable = Runnable {
        _binding?.errorText?.visibility = View.GONE
    }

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

        try {
            validateModels()
            recognitionViewModel = ViewModelProvider(this)[ActivityRecognitionViewModel::class.java]
            recognitionViewModel.initializeManagers(requireContext())
        } catch (e: Exception) {
            Log.e("HomeFragment", "Initialization failed", e)
            val reason = e.message ?: getString(R.string.error_unknown)
            showError(getString(R.string.error_init_failed, reason))
            return
        }

        setupUI()
        observeViewModel()
    }

    private fun setupUI() {
        binding.controlButton.setOnClickListener { toggleRecognition() }
        updateServiceUI(false)
        updateDataInfo(0, SensorDataManager.WINDOW_SIZE, false)
        binding.recognitionBadge.visibility = View.GONE
    }

    private fun observeViewModel() {
        recognitionViewModel.recognitionState.observe(viewLifecycleOwner) { result ->
            latestResult = result
            updateRecognitionUI(result)
        }

        recognitionViewModel.isServiceRunning.observe(viewLifecycleOwner) { isRunning ->
            updateServiceUI(isRunning)
            latestResult?.let { updateRecognitionUI(it) }
        }

        recognitionViewModel.errorMessage.observe(viewLifecycleOwner) { error ->
            if (!error.isNullOrBlank()) {
                showError(error)
            }
        }
    }

    private fun updateRecognitionUI(result: ActivityRecognitionViewModel.RecognitionResult) {
        val isRunning = recognitionViewModel.isServiceRunning.value ?: false
        val unknown = ActivityLabelMapper.labelFor(-1)

        val displayActivity = when {
            !isRunning -> getString(R.string.activity_idle)
            result.bufferSize < result.windowSize -> getString(R.string.activity_waiting)
            result.activity == unknown -> getString(R.string.activity_waiting)
            else -> result.activity
        }

        binding.currentActivityText.text = displayActivity
        binding.activityIcon.setImageResource(recognitionViewModel.getActivityIcon(result.activity))
        binding.activityIcon.setColorFilter(recognitionViewModel.getActivityColor(result.activity))

        updateDataInfo(result.bufferSize, result.windowSize, isRunning)

        if (isRunning && result.inferenceCount > lastInferenceCount) {
            lastInferenceCount = result.inferenceCount
            flashRecognitionBadge()
        }
        animateActivityCard()
    }

    private fun updateServiceUI(isRunning: Boolean) {
        val statusText = if (isRunning) {
            getString(R.string.service_running)
        } else {
            getString(R.string.service_stopped)
        }
        val statusDot = if (isRunning) {
            getString(R.string.status_dot_running)
        } else {
            getString(R.string.status_dot_stopped)
        }

        val statusColor = ContextCompat.getColor(
            requireContext(),
            if (isRunning) R.color.success else R.color.danger
        )

        binding.statusIndicator.text = statusDot
        binding.statusIndicator.setTextColor(statusColor)
        binding.serviceStatusText.text = statusText

        binding.controlButton.text = getString(
            if (isRunning) R.string.action_stop_recognition else R.string.action_start_recognition
        )
        binding.controlButton.backgroundTintList = ColorStateList.valueOf(
            ContextCompat.getColor(
                requireContext(),
                if (isRunning) R.color.action_stop else R.color.action_start
            )
        )

        if (!isRunning) {
            lastInferenceCount = 0
            binding.recognitionBadge.animate().cancel()
            binding.recognitionBadge.visibility = View.GONE
        }

        animateStatusPulse()
        animateControlButton()
    }

    private fun updateDataInfo(bufferSize: Int, windowSize: Int, isRunning: Boolean) {
        val progressText = if (isRunning) {
            getString(R.string.window_progress_running)
        } else {
            getString(R.string.window_progress_stopped)
        }

        val windowProgress = bufferSize.coerceAtMost(windowSize)
        binding.windowProgressBar.max = windowSize
        binding.windowProgressBar.setProgressCompat(windowProgress, true)
        binding.windowProgressText.text = progressText
    }

    private fun flashRecognitionBadge() {
        _binding?.let { currentBinding ->
            currentBinding.recognitionBadge.animate().cancel()
            currentBinding.recognitionBadge.alpha = 0f
            currentBinding.recognitionBadge.scaleX = 0.92f
            currentBinding.recognitionBadge.scaleY = 0.92f
            currentBinding.recognitionBadge.visibility = View.VISIBLE

            currentBinding.recognitionBadge.animate()
                .alpha(1f)
                .scaleX(1f)
                .scaleY(1f)
                .setDuration(130)
                .withEndAction {
                    currentBinding.recognitionBadge.animate()
                        .alpha(0f)
                        .setStartDelay(420)
                        .setDuration(220)
                        .withEndAction {
                            currentBinding.recognitionBadge.visibility = View.GONE
                        }
                        .start()
                }
                .start()
        }
    }

    private fun toggleRecognition() {
        val isRunning = recognitionViewModel.isServiceRunning.value ?: false

        if (isRunning) {
            recognitionViewModel.stopRecognition()
            Toast.makeText(context, getString(R.string.toast_service_stopped), Toast.LENGTH_SHORT).show()
            return
        }

        try {
            recognitionViewModel.startRecognition()
            Toast.makeText(context, getString(R.string.toast_service_started), Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            val reason = e.message ?: getString(R.string.error_unknown)
            showError(getString(R.string.error_start_failed, reason))
        }
    }

    private fun validateModels() {
        val pretrainResult = ModelValidator.validateModel(requireContext(), "mobile_pretrain_model.pt")
        if (!pretrainResult.isValid) {
            throw IllegalStateException(
                getString(
                    R.string.error_model_invalid,
                    getString(R.string.model_name_pretrain),
                    pretrainResult.message
                )
            )
        }

        val classifierResult = ModelValidator.validateModel(requireContext(), "mobile_classifier_model.pt")
        if (!classifierResult.isValid) {
            throw IllegalStateException(
                getString(
                    R.string.error_model_invalid,
                    getString(R.string.model_name_classifier),
                    classifierResult.message
                )
            )
        }
    }

    private fun showError(error: String) {
        _binding?.let { currentBinding ->
            currentBinding.errorText.removeCallbacks(hideErrorRunnable)
            currentBinding.errorText.text = error
            currentBinding.errorText.visibility = View.VISIBLE
            currentBinding.errorText.postDelayed(hideErrorRunnable, 3500)
        }
    }

    private fun animateStatusPulse() {
        binding.statusIndicator.animate().cancel()
        binding.statusIndicator.alpha = 0.55f
        binding.statusIndicator.animate()
            .alpha(1f)
            .setDuration(180)
            .start()
    }

    private fun animateControlButton() {
        binding.controlButton.animate().cancel()
        binding.controlButton.scaleX = 0.985f
        binding.controlButton.scaleY = 0.985f
        binding.controlButton.animate()
            .scaleX(1f)
            .scaleY(1f)
            .setDuration(180)
            .start()
    }

    private fun animateActivityCard() {
        binding.activityCard.animate().cancel()
        binding.activityCard.scaleX = 0.992f
        binding.activityCard.scaleY = 0.992f
        binding.activityCard.alpha = 0.94f
        binding.activityCard.animate()
            .scaleX(1f)
            .scaleY(1f)
            .alpha(1f)
            .setDuration(200)
            .start()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding?.errorText?.removeCallbacks(hideErrorRunnable)
        _binding?.recognitionBadge?.animate()?.cancel()
        if (::recognitionViewModel.isInitialized) {
            recognitionViewModel.stopRecognition()
        }
        _binding = null
    }
}
