package com.example.ui.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.BankAccount
import com.example.data.model.TxType
import com.example.data.model.UpiRecipient
import com.example.data.preferences.SavedUpiContact
import com.example.ui.components.BankChip
import com.example.ui.components.InitialsAvatar
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.util.UpiQrParser
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PayContactsSheet(
    savedContacts: List<SavedUpiContact> = emptyList(),
    onSaveContact: (id: String?, label: String, upiId: String) -> Unit = { _, _, _ -> },
    onDeleteContact: (String) -> Unit = {},
    onRecipientSelected: (UpiRecipient) -> Unit,
    onDismiss: () -> Unit
) {
    var input by remember { mutableStateOf("") }
    var customName by remember { mutableStateOf("") }
    var editingContactId by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    val matchingContacts = remember(savedContacts, input, customName) {
        val q = input.trim().lowercase(Locale.ENGLISH)
        val nq = customName.trim().lowercase(Locale.ENGLISH)
        if (q.isEmpty() && nq.isEmpty()) savedContacts
        else savedContacts.filter { c ->
            (q.isNotEmpty() && (c.label.lowercase(Locale.ENGLISH).contains(q) || c.upiId.lowercase(Locale.ENGLISH).contains(q))) ||
                (nq.isNotEmpty() && c.label.lowercase(Locale.ENGLISH).contains(nq))
        }
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(Icons.Default.Contacts, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(
                    text = "Local UPI ID & Contact Directory",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
            }
            Text(
                text = "Search saved local contacts, enter a UPI ID (name@bank), or save a contact locally. Never looks up external bank details without authorization.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            OutlinedTextField(
                value = input,
                onValueChange = {
                    input = it
                    error = null
                },
                label = { Text("Search Contact, Mobile, or UPI ID") },
                placeholder = { Text("name@okaxis or 9876543210") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("contact_upi_input")
            )

            OutlinedTextField(
                value = customName,
                onValueChange = { if (it.length <= 60) customName = it },
                label = { Text("Contact Label / Payee Name") },
                placeholder = { Text("e.g. Rohan Verma") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("contact_name_input")
            )

            error?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        val parsed = UpiQrParser.fromManualInput(
                            input = input,
                            customName = customName,
                            txType = TxType.CONTACT
                        )
                        if (parsed == null) {
                            error = "Enter a valid UPI ID (name@bank) or 10-digit number to save."
                        } else {
                            onSaveContact(editingContactId, parsed.displayName, parsed.upiId)
                            editingContactId = null
                            error = null
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("save_local_contact_button")
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (editingContactId != null) "Update" else "Save Contact")
                }

                Button(
                    onClick = {
                        val recipient = UpiQrParser.fromManualInput(
                            input = input,
                            customName = customName,
                            txType = TxType.CONTACT
                        )
                        if (recipient == null) {
                            error = "Enter a valid 10-digit mobile number or UPI ID (name@bank)."
                        } else {
                            onDismiss()
                            onRecipientSelected(recipient)
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("contact_continue_button")
                ) {
                    Text("Continue to Pay")
                }
            }

            if (matchingContacts.isNotEmpty()) {
                Text(
                    text = "Saved Local Contacts",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = 4.dp)
                )
                matchingContacts.forEach { contact ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                onDismiss()
                                onRecipientSelected(
                                    UpiRecipient(
                                        displayName = contact.label,
                                        bankingName = contact.label.uppercase(Locale.ENGLISH),
                                        upiId = contact.upiId,
                                        bankName = contact.bankName,
                                        txType = TxType.CONTACT
                                    )
                                )
                            }
                            .testTag("saved_contact_${contact.id}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            InitialsAvatar(name = contact.label, size = 38.dp)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = contact.label,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "${contact.upiId} • ${contact.bankName}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = JetBrainsMonoFamily,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(
                                onClick = {
                                    editingContactId = contact.id
                                    input = contact.upiId
                                    customName = contact.label
                                    error = null
                                }
                            ) {
                                Icon(Icons.Default.Edit, contentDescription = "Edit contact", modifier = Modifier.size(18.dp))
                            }
                            IconButton(onClick = { onDeleteContact(contact.id) }) {
                                Icon(Icons.Default.DeleteOutline, contentDescription = "Delete contact", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BankTransferSheet(
    onRecipientSelected: (UpiRecipient) -> Unit,
    onDismiss: () -> Unit
) {
    var accountNumber by remember { mutableStateOf("") }
    var confirmAccount by remember { mutableStateOf("") }
    var ifsc by remember { mutableStateOf("") }
    var holderName by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(Icons.Default.AccountBalance, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(
                    text = "Bank Account Transfer",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
            }

            OutlinedTextField(
                value = accountNumber,
                onValueChange = { raw ->
                    accountNumber = raw.filter { it.isDigit() }.take(18)
                    error = null
                },
                label = { Text("Account Number") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("bank_acct_input")
            )

            OutlinedTextField(
                value = confirmAccount,
                onValueChange = { raw ->
                    confirmAccount = raw.filter { it.isDigit() }.take(18)
                    error = null
                },
                label = { Text("Re-enter Account Number") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = ifsc,
                onValueChange = { raw ->
                    ifsc = raw.uppercase(Locale.ENGLISH).filter { it.isLetterOrDigit() }.take(11)
                    error = null
                },
                label = { Text("IFSC Code") },
                placeholder = { Text("HDFC0001234") },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = holderName,
                onValueChange = {
                    if (it.length <= 60) holderName = it
                    error = null
                },
                label = { Text("Recipient Name") },
                placeholder = { Text("e.g. Priya Nair") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )

            error?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Button(
                onClick = {
                    when {
                        accountNumber.length < 6 -> error = "Enter a valid bank account number."
                        accountNumber != confirmAccount -> error = "Account numbers do not match."
                        ifsc.length != 11 -> error = "Enter a valid 11-character IFSC code."
                        holderName.isBlank() -> error = "Enter the recipient's account holder name."
                        else -> {
                            val bankName = resolveBankFromIfsc(ifsc)
                            val last4 = accountNumber.takeLast(4)
                            val recipient = UpiRecipient(
                                displayName = holderName.trim(),
                                bankingName = holderName.trim().uppercase(Locale.ENGLISH),
                                upiId = "${accountNumber}@${ifsc.take(4).lowercase()}.ifsc.npci",
                                bankName = "$bankName (•••• $last4)",
                                txType = TxType.BANK_TRANSFER
                            )
                            onDismiss()
                            onRecipientSelected(recipient)
                        }
                    }
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("bank_transfer_continue_button")
            ) {
                Text("Proceed to Amount")
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SelfTransferSheet(
    accounts: List<BankAccount>,
    onSelectSelfTransferTarget: (source: BankAccount, target: BankAccount) -> Unit,
    onDismiss: () -> Unit
) {
    val primary = accounts.firstOrNull { it.primary } ?: accounts.firstOrNull()
    val secondary = accounts.firstOrNull { it.id != primary?.id }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(Icons.Default.SwapHoriz, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(
                    text = "Self Transfer",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
            }
            Text(
                text = "Move money instantly between your linked PayPulse bank accounts.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (primary != null && secondary != null) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .clickable {
                            onDismiss()
                            onSelectSelfTransferTarget(primary, secondary)
                        }
                        .testTag("self_transfer_primary_to_secondary")
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "From ${primary.bankName} ${primary.maskedAccount}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "To ${secondary.bankName} ${secondary.maskedAccount}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        BankChip(bankName = secondary.bankName)
                    }
                }

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .clickable {
                            onDismiss()
                            onSelectSelfTransferTarget(secondary, primary)
                        }
                        .testTag("self_transfer_secondary_to_primary")
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "From ${secondary.bankName} ${secondary.maskedAccount}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "To ${primary.bankName} ${primary.maskedAccount}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        BankChip(bankName = primary.bankName)
                    }
                }
            } else {
                Text(
                    text = "Link a second bank account to perform self transfers.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

private fun resolveBankFromIfsc(ifsc: String): String {
    return when (ifsc.take(4)) {
        "HDFC" -> "HDFC Bank"
        "SBIN" -> "State Bank of India"
        "ICIC" -> "ICICI Bank"
        "UTIB" -> "Axis Bank"
        "KKBK" -> "Kotak Mahindra Bank"
        "YESB" -> "Yes Bank"
        "BARB" -> "Bank of Baroda"
        "PUNB" -> "Punjab National Bank"
        else -> "${ifsc.take(4)} Bank"
    }
}
