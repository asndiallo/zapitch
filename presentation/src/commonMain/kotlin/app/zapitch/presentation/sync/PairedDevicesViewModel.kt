package app.zapitch.presentation.sync

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.zapitch.domain.model.DeviceId
import app.zapitch.domain.model.PairedDevice
import app.zapitch.domain.port.PairedDevices
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** The devices this one is kept the same as. What's here stays when one of them goes. */
public class PairedDevicesViewModel(
    private val paired: PairedDevices,
) : ViewModel() {
    public val devices: StateFlow<List<PairedDevice>> =
        paired.devices().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    public fun remove(device: DeviceId) {
        viewModelScope.launch { paired.remove(device) }
    }
}
